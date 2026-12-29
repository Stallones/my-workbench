package cn.iocoder.yudao.module.erp.dal.mysql.purchase;

import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ErpPurchaseKeywordQueryTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseOrderDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseInDO.class);
    }

    @Test
    void purchaseOrderKeyword_matchesNoOrRemarkInOnePagedQuery() {
        ErpPurchaseOrderPageReqVO reqVO = new ErpPurchaseOrderPageReqVO();
        reqVO.setKeyword("No.2166545");

        MPJLambdaWrapperX<ErpPurchaseOrderDO> wrapper =
                ErpPurchaseOrderMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("no LIKE")
                .containsIgnoringCase("OR")
                .contains("remark LIKE");
        assertThat(wrapper.getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("No.2166545"));
    }

    @Test
    void purchaseInKeyword_matchesNoOrRemarkInOnePagedQuery() {
        ErpPurchaseInPageReqVO reqVO = new ErpPurchaseInPageReqVO();
        reqVO.setKeyword("No.2166545");

        MPJLambdaWrapperX<ErpPurchaseInDO> wrapper =
                ErpPurchaseInMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("no LIKE")
                .containsIgnoringCase("OR")
                .contains("remark LIKE");
        assertThat(wrapper.getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("No.2166545"));
    }

    @Test
    void legacyNoAndRemarkFields_keepExistingAndSemantics() {
        ErpPurchaseOrderPageReqVO reqVO = new ErpPurchaseOrderPageReqVO();
        reqVO.setNo("CGDD301");
        reqVO.setRemark("送货单");

        MPJLambdaWrapperX<ErpPurchaseOrderDO> wrapper =
                ErpPurchaseOrderMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("no LIKE")
                .contains("remark LIKE")
                .doesNotContain(" OR ");
    }
}
