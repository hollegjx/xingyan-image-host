package learn.gjx.tuku1.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/** 长期分享直链：url 指向公共桶中的随机副本，撤销后立即失效。 */
@Data
public class PictureShareVO implements Serializable {
    private Long pictureId;
    private Long spaceId;
    private String pictureName;
    private String spaceName;
    private Integer spaceType;
    private String url;
    private Date createTime;
    private static final long serialVersionUID = 1L;
}
