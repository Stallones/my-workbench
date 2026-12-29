package cn.iocoder.yudao.module.erp.dal.mysql.purchase;


import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ERP 采购入库 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpPurchaseInMapper extends BaseMapperX<ErpPurchaseInDO> {

    default PageResult<ErpPurchaseInDO> selectPage(ErpPurchaseInPageReqVO reqVO) {
        MPJLambdaWrapperX<ErpPurchaseInDO> query = buildPageQuery(reqVO);
        return selectJoinPage(reqVO, ErpPurchaseInDO.class, query);
    }

    static MPJLambdaWrapperX<ErpPurchaseInDO> buildPageQuery(ErpPurchaseInPageReqVO reqVO) {
        MPJLambdaWrapperX<ErpPurchaseInDO> query = new MPJLambdaWrapperX<ErpPurchaseInDO>()
                .likeIfPresent(ErpPurchaseInDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpPurchaseInDO::getSupplierId, reqVO.getSupplierId())
                .betweenIfPresent(ErpPurchaseInDO::getInTime, reqVO.getInTime())
                .eqIfPresent(ErpPurchaseInDO::getStatus, reqVO.getStatus())
                .likeIfPresent(ErpPurchaseInDO::getRemark, reqVO.getRemark())
                .eqIfPresent(ErpPurchaseInDO::getCreator, reqVO.getCreator())
                .eqIfPresent(ErpPurchaseInDO::getAccountId, reqVO.getAccountId())
                .likeIfPresent(ErpPurchaseInDO::getOrderNo, reqVO.getOrderNo())
                .eqIfPresent(ErpPurchaseInDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpPurchaseInDO::getInvoiceType, reqVO.getInvoiceType())
                .eqIfPresent(ErpPurchaseInDO::getInvoiceStatus, reqVO.getInvoiceStatus())
                .eqIfPresent(ErpPurchaseInDO::getSettlementMode, reqVO.getSettlementMode())
                .orderByDesc(ErpPurchaseInDO::getId);
        if (StrUtil.isNotBlank(reqVO.getKeyword())) {
            String keyword = StrUtil.trim(reqVO.getKeyword());
            query.and(wrapper -> wrapper
                    .like(ErpPurchaseInDO::getNo, keyword)
                    .or()
                    .like(ErpPurchaseInDO::getRemark, keyword));
        }
        // 付款状态。为什么需要 t. 的原因，是因为联表查询时，需要指定表名，不然会报字段不存在的错误
        if (Objects.equals(reqVO.getPaymentStatus(), ErpPurchaseInPageReqVO.PAYMENT_STATUS_NONE)) {
            query.eq(ErpPurchaseInDO::getPaymentPrice, 0);
        } else if (Objects.equals(reqVO.getPaymentStatus(), ErpPurchaseInPageReqVO.PAYMENT_STATUS_PART)) {
            query.gt(ErpPurchaseInDO::getPaymentPrice, 0).apply("t.payment_price < t.total_price");
        } else if (Objects.equals(reqVO.getPaymentStatus(), ErpPurchaseInPageReqVO.PAYMENT_STATUS_ALL)) {
            query.apply("t.payment_price = t.total_price");
        }
        if (Boolean.TRUE.equals(reqVO.getPaymentEnable())) {
            query.eq(ErpPurchaseInDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                    .apply("t.payment_price < t.total_price");
        }
        if (reqVO.getWarehouseId() != null || reqVO.getBoqItemId() != null
                || reqVO.getProductId() != null || StrUtil.isNotBlank(reqVO.getInKey())) {
            query.leftJoin(ErpPurchaseInItemDO.class, ErpPurchaseInItemDO::getInId, ErpPurchaseInDO::getId)
                    .eq(reqVO.getWarehouseId() != null, ErpPurchaseInItemDO::getWarehouseId, reqVO.getWarehouseId())
                    .eq(reqVO.getBoqItemId() != null, ErpPurchaseInItemDO::getBoqItemId, reqVO.getBoqItemId())
                    .eq(reqVO.getProductId() != null, ErpPurchaseInItemDO::getProductId, reqVO.getProductId())
                    .like(StrUtil.isNotBlank(reqVO.getInKey()), ErpPurchaseInItemDO::getInKey, StrUtil.trim(reqVO.getInKey()))
                    .groupBy(ErpPurchaseInDO::getId); // 避免 1 对多查询，产生相同的 1
        }
        return query;
    }

    default int updateByIdAndStatus(Long id, Integer status, ErpPurchaseInDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ErpPurchaseInDO>()
                .eq(ErpPurchaseInDO::getId, id).eq(ErpPurchaseInDO::getStatus, status));
    }

    default ErpPurchaseInDO selectByNo(String no) {
        return selectOne(ErpPurchaseInDO::getNo, no);
    }

    default ErpPurchaseInDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpPurchaseInDO::getId, id);
    }

    default List<ErpPurchaseInDO> selectListByOrderId(Long orderId) {
        return selectList(ErpPurchaseInDO::getOrderId, orderId);
    }

    default List<ErpPurchaseInDO> selectListByOrderIdAndStatus(Long orderId, Integer status) {
        return selectList(new LambdaQueryWrapper<ErpPurchaseInDO>()
                .eq(ErpPurchaseInDO::getOrderId, orderId)
                .eq(ErpPurchaseInDO::getStatus, status));
    }

    /**
     * 报销可关联的未结清采购入库单：已审核且含税总额 > 已付/已核销金额。
     */
    default List<ErpPurchaseInDO> selectListEligibleForReimburse(Long projectId, String keyword) {
        return selectList(new LambdaQueryWrapperX<ErpPurchaseInDO>()
                .eq(ErpPurchaseInDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                .eqIfPresent(ErpPurchaseInDO::getProjectId, projectId)
                .likeIfPresent(ErpPurchaseInDO::getNo, keyword)
                .apply("total_price > payment_price")
                .orderByDesc(ErpPurchaseInDO::getId));
    }

    /**
     * 已审核入库单票税汇总：含税总额、专票可抵扣进项税、待收票金额。
     */
    @Select("<script>" +
            "SELECT COALESCE(SUM(total_price), 0) AS \"totalAmount\", " +
            "COALESCE(SUM(CASE WHEN invoice_type = 'SPECIAL' THEN total_tax_price ELSE 0 END), 0) AS \"deductibleTax\", " +
            "COALESCE(SUM(CASE WHEN invoice_status = 'UNRECEIVED' THEN total_price ELSE 0 END), 0) AS \"pendingInvoiceAmount\" " +
            "FROM erp_purchase_in WHERE deleted = 0 AND status = 20 " +
            "<if test='req.no != null and req.no != \"\"'>AND no LIKE CONCAT('%', #{req.no}, '%') </if>" +
            "<if test='req.orderNo != null and req.orderNo != \"\"'>AND order_no LIKE CONCAT('%', #{req.orderNo}, '%') </if>" +
            "<if test='req.supplierId != null'>AND supplier_id = #{req.supplierId} </if>" +
            "<if test='req.projectId != null'>AND project_id = #{req.projectId} </if>" +
            "<if test='req.accountId != null'>AND account_id = #{req.accountId} </if>" +
            "<if test='req.creator != null and req.creator != \"\"'>AND creator = #{req.creator} </if>" +
            "<if test='req.invoiceType != null and req.invoiceType != \"\"'>AND invoice_type = #{req.invoiceType} </if>" +
            "<if test='req.invoiceStatus != null and req.invoiceStatus != \"\"'>AND invoice_status = #{req.invoiceStatus} </if>" +
            "<if test='req.inTime != null and req.inTime.length == 2'>AND in_time BETWEEN #{req.inTime[0]} AND #{req.inTime[1]} </if>" +
            "</script>")
    Map<String, Object> selectInvoiceSummary(@Param("req") ErpPurchaseInPageReqVO reqVO);

}
