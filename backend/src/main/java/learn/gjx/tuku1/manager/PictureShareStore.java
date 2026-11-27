package learn.gjx.tuku1.manager;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.util.List;

/**
 * 长期分享副本的撤销入口。删除分享行与登记公共副本清理在同一事务内完成，
 * 删除私有图、替换展示图、空间或主人失效时都会撤销，公共副本由清理队列删除。
 */
@Component
@Slf4j
public class PictureShareStore {
    @Resource private JdbcTemplate jdbc;
    @Resource private PictureFileCleanupManager cleanup;
    @Resource private TransactionTemplate transactionTemplate;

    /** 调用方必须已持有该图片所在空间的写锁。 */
    public int revokeForPicture(Long pictureId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Share revocation requires a business transaction");
        List<String> urls = jdbc.queryForList("SELECT shareUrl FROM picture_share WHERE pictureId=? FOR UPDATE", String.class, pictureId);
        if (urls.isEmpty()) return 0;
        jdbc.update("DELETE FROM picture_share WHERE pictureId=?", pictureId);
        cleanup.enqueueCommitted(urls);
        return urls.size();
    }

    /** 兜底：未经过写入钩子的变更（如停用个人空间主人）也会在几分钟内撤销分享。团队空间不随创建者停用而撤销。 */
    @Scheduled(fixedDelayString = "${picture.share.reconcile-delay-ms:300000}", initialDelay = 60000)
    public void revokeStale() {
        List<Long> stale;
        try {
            stale = jdbc.queryForList(
                "SELECT s.pictureId FROM picture_share s"
                    + " LEFT JOIN picture p ON p.id=s.pictureId"
                    + " LEFT JOIN space sp ON sp.id=s.spaceId"
                    + " LEFT JOIN user owner ON owner.id=sp.userId"
                    + " WHERE p.id IS NULL OR p.isDelete<>0 OR p.spaceId IS NULL OR p.spaceId<>s.spaceId"
                    + " OR p.url IS NULL OR p.url<>s.sourceUrl OR p.uploadStatus<>1"
                    + " OR sp.id IS NULL OR sp.isDelete<>0 OR (sp.spaceType=0 AND (owner.id IS NULL OR owner.isDelete<>0))"
                    + " ORDER BY s.id LIMIT 200", Long.class);
        } catch (RuntimeException error) {
            log.error("分享副本对账查询失败", error);
            return;
        }
        for (Long pictureId : stale) {
            try {
                transactionTemplate.execute(status -> revokeForPicture(pictureId));
                log.info("已撤销失效的分享直链，pictureId={}", pictureId);
            } catch (RuntimeException error) {
                log.error("撤销失效分享直链失败，pictureId={}", pictureId, error);
            }
        }
    }

}
