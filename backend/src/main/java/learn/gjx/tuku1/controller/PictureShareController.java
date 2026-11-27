package learn.gjx.tuku1.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import learn.gjx.tuku1.annotation.AuthCheck;
import learn.gjx.tuku1.common.BaseResponse;
import learn.gjx.tuku1.exception.ErrorCode;
import learn.gjx.tuku1.exception.ThrowUtils;
import learn.gjx.tuku1.model.dto.picture.PicturePublishRequest;
import learn.gjx.tuku1.model.dto.picture.PictureShareListRequest;
import learn.gjx.tuku1.model.vo.PictureShareVO;
import learn.gjx.tuku1.service.PictureShareService;
import learn.gjx.tuku1.service.UserService;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 空间图片长期分享直链：展示图复制到公共桶随机路径，访问者直连 COS；撤销即删除副本。 */
@RestController
@RequestMapping("/picture/share")
public class PictureShareController {
    @Resource private PictureShareService shares;
    @Resource private UserService userService;

    @PostMapping("/create")
    @AuthCheck
    public BaseResponse<PictureShareVO> create(@RequestBody PicturePublishRequest input,
                                               HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        ThrowUtils.throwIf(input == null, ErrorCode.PARAMS_ERROR);
        return BaseResponse.success(shares.create(input.getPictureId(), userService.getLoginUser(request)));
    }

    /** 没有有效分享时 data 为 null。 */
    @PostMapping("/get")
    @AuthCheck
    public BaseResponse<PictureShareVO> get(@RequestBody PicturePublishRequest input,
                                            HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        ThrowUtils.throwIf(input == null, ErrorCode.PARAMS_ERROR);
        return BaseResponse.success(shares.get(input.getPictureId(), userService.getLoginUser(request)));
    }

    @PostMapping("/revoke")
    @AuthCheck
    public BaseResponse<Boolean> revoke(@RequestBody PicturePublishRequest input,
                                        HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        ThrowUtils.throwIf(input == null, ErrorCode.PARAMS_ERROR);
        return BaseResponse.success(shares.revoke(input.getPictureId(), userService.getLoginUser(request)));
    }

    /** 个人空间及自己管理的团队空间中的有效分享。 */
    @PostMapping("/list/my")
    @AuthCheck
    public BaseResponse<Page<PictureShareVO>> listMine(@RequestBody(required = false) PictureShareListRequest input,
                                                       HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        PictureShareListRequest page = input == null ? new PictureShareListRequest() : input;
        return BaseResponse.success(shares.listManageable(page.getCurrent(), page.getPageSize(), userService.getLoginUser(request)));
    }

    private void noStore(HttpServletResponse response) {
        response.setHeader("Cache-Control", "private, no-store");
        response.setHeader("Vary", "Cookie");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}
