package learn.gjx.tuku1.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import learn.gjx.tuku1.exception.BusinessException;
import learn.gjx.tuku1.exception.ErrorCode;
import learn.gjx.tuku1.manager.FileManager;
import learn.gjx.tuku1.manager.PictureFileCleanupManager;
import learn.gjx.tuku1.manager.PictureShareStore;
import learn.gjx.tuku1.manager.space.PictureAccessManager;
import learn.gjx.tuku1.model.entity.Picture;
import learn.gjx.tuku1.model.entity.User;
import learn.gjx.tuku1.model.vo.PictureShareVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.util.*;

/**
 * 空间图片长期分享直链：把展示图复制到公共桶 public/share/ 下的 256 位随机路径，
 * 访问者直接从 COS 读取，不经过本站服务器。权限与投稿、临时直链一致：个人空间主人或团队管理员。
 * 每张图片最多一条有效分享；撤销即删除副本。
 */
@Service
@Slf4j
public class PictureShareService {
    @Resource private PictureServicePublication publication;
    @Resource private FileManager files;
    @Resource private PictureFileCleanupManager cleanup;
    @Resource private PictureShareStore store;
    @Resource private JdbcTemplate jdbc;
    @Resource private TransactionTemplate transactionTemplate;

    private static final String SELECT_VO = "SELECT s.pictureId,s.spaceId,s.shareUrl,s.createTime,p.name,sp.spaceName,sp.spaceType"
            + " FROM picture_share s JOIN picture p ON p.id=s.pictureId AND p.isDelete=0 AND p.url=s.sourceUrl"
            + " JOIN space sp ON sp.id=s.spaceId AND sp.isDelete=0";
    private static final RowMapper<PictureShareVO> VO = (rs, row) -> {
        PictureShareVO vo = new PictureShareVO();
        vo.setPictureId(rs.getLong("pictureId"));
        vo.setSpaceId(rs.getLong("spaceId"));
        vo.setUrl(rs.getString("shareUrl"));
        vo.setCreateTime(rs.getTimestamp("createTime"));
        vo.setPictureName(rs.getString("name"));
        vo.setSpaceName(rs.getString("spaceName"));
        vo.setSpaceType(rs.getInt("spaceType"));
        return vo;
    };

    public PictureShareVO create(Long pictureId, User actor) {
        Picture expected = publication.readableSource(pictureId, actor);
        requireDisplayVariant(expected);
        PictureShareVO existing = find(pictureId);
        if (existing != null) return existing;
        // 云端复制不持有业务锁；目标对象已在复制前独立登记清理凭据。
        String url = files.copyPrivateForShare(expected);
        boolean[] inserted = {false};
        boolean kept = false;
        try {
            PictureShareVO result = transactionTemplate.execute(status -> {
                Picture current = publication.lockedSource(expected, actor);
                List<String> sources = jdbc.queryForList(
                        "SELECT sourceUrl FROM picture_share WHERE pictureId=? FOR UPDATE", String.class, pictureId);
                if (!sources.isEmpty()) {
                    // 并发请求已生成有效分享：沿用它，丢弃本次副本。
                    if (Objects.equals(sources.get(0), current.getUrl())) return find(pictureId);
                    store.revokeForPicture(pictureId);
                }
                cleanup.adopt(Collections.singletonList(url));
                jdbc.update("INSERT INTO picture_share(pictureId,spaceId,creatorId,sourceUrl,shareUrl,createTime) VALUES(?,?,?,?,?,?)",
                        pictureId, current.getSpaceId(), actor.getId(), current.getUrl(), url, new Date());
                inserted[0] = true;
                return find(pictureId);
            });
            kept = inserted[0];
            if (result == null) throw failure(ErrorCode.OPERATION_ERROR, "生成分享链接失败，请重试");
            return result;
        } catch (RuntimeException error) {
            if (error instanceof BusinessException) throw error;
            log.error("保存分享直链失败，pictureId={}", pictureId, error);
            throw failure(ErrorCode.OPERATION_ERROR, "生成分享链接失败，请重试");
        } finally {
            if (!kept) cleanup.deleteQuietly(url, "share-not-kept");
        }
    }

    public boolean revoke(Long pictureId, User actor) {
        Picture expected = publication.readableSource(pictureId, actor);
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            publication.lockedSource(expected, actor);
            return store.revokeForPicture(pictureId) > 0;
        }));
    }

    /** 当前有效分享；没有时返回 null。 */
    public PictureShareVO get(Long pictureId, User actor) {
        publication.readableSource(pictureId, actor);
        return find(pictureId);
    }

    /** 个人空间里的分享，以及自己担任管理员的团队空间里的分享。 */
    public Page<PictureShareVO> listManageable(long current, long pageSize, User actor) {
        PictureAccessManager.requireActiveUser(actor);
        if (current < 1 || pageSize < 1 || pageSize > 20) throw failure(ErrorCode.PARAMS_ERROR, "分页参数不合法");
        String scope = " WHERE ((sp.spaceType=0 AND sp.userId=?) OR (sp.spaceType=1 AND EXISTS"
                + " (SELECT 1 FROM space_user su WHERE su.spaceId=sp.id AND su.userId=? AND su.spaceRole='admin')))";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + SELECT_VO + scope + ") t", Long.class, actor.getId(), actor.getId());
        Page<PictureShareVO> page = new Page<>(current, pageSize, total == null ? 0 : total);
        page.setRecords(jdbc.query(SELECT_VO + scope + " ORDER BY s.createTime DESC, s.id DESC LIMIT ? OFFSET ?", VO,
                actor.getId(), actor.getId(), pageSize, (current - 1) * pageSize));
        return page;
    }

    private PictureShareVO find(Long pictureId) {
        List<PictureShareVO> rows = jdbc.query(SELECT_VO + " WHERE s.pictureId=?", VO, pictureId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 与临时直链一致：只分享经数据万象处理的展示图，不公开可能带拍摄信息的原图。 */
    private void requireDisplayVariant(Picture picture) {
        if (picture.getUrl() == null || Objects.equals(picture.getUrl(), picture.getOriginalUrl()))
            throw failure(ErrorCode.OPERATION_ERROR, "这张图片没有独立展示图，不能生成分享链接");
    }

    private BusinessException failure(ErrorCode code, String message) {
        log.warn("分享直链请求被拒绝：{}", message);
        return new BusinessException(code, message);
    }
}
