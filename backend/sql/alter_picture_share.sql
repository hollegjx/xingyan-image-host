-- 长期分享直链：空间图片展示图在公共桶 public/share/ 下的随机副本。
-- 部署前备份；代码回滚可保留本表，但应先撤销全部分享以删除公共副本。
-- 仅另获用户确认后可执行：DROP TABLE picture_share;
CREATE TABLE IF NOT EXISTS picture_share (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    pictureId BIGINT NOT NULL,
    spaceId BIGINT NOT NULL,
    creatorId BIGINT NOT NULL,
    sourceUrl VARCHAR(512) NOT NULL,
    shareUrl VARCHAR(512) NOT NULL,
    createTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_share_picture (pictureId),
    UNIQUE KEY uk_share_url (shareUrl),
    INDEX idx_share_space (spaceId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
