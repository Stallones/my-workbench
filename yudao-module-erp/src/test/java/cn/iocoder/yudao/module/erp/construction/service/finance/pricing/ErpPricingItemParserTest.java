package cn.iocoder.yudao.module.erp.construction.service.finance.pricing;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ErpPricingItemParser} 单元测试
 */
class ErpPricingItemParserTest {

    @Test
    void parse_dy0001_lowPressurePipeCarbonSteel() {
        ErpBoqItemDO boq = ErpBoqItemDO.builder()
                .category("LOW_PRESSURE")
                .itemCode("DY-0001")
                .itemName("无缝管")
                .spec("低压碳钢管电弧焊直径15mm内")
                .material("20#")
                .build();
        ErpPricingItemParser.ParsedFields res = ErpPricingItemParser.parse(boq);
        assertThat(res.category()).isEqualTo("LOW_PRESSURE_PIPE");
        assertThat(res.specMode()).isEqualTo("STANDARD");
        assertThat(res.name()).isEqualTo("无缝钢管");
        assertThat(res.material()).isEqualTo("碳钢");
        assertThat(res.materialGrade()).isEqualTo("20#");
        assertThat(res.connMethod()).isEqualTo("电弧焊");
        assertThat(res.dn()).isEqualTo("15mm");
        assertThat(res.description()).isEqualTo("无缝管-低压碳钢管电弧焊直径15mm内");
    }

    @Test
    void parse_flangePlSoAndWn() {
        ErpPricingItemParser.ParsedFields plSo = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("LOW_PRESSURE")
                .itemCode("DY-0013")
                .itemName("法兰")
                .spec("低压碳钢管法兰（PL、SO)电弧焊直径15mm内")
                .material("20#")
                .build());
        assertThat(plSo.category()).isEqualTo("LOW_PRESSURE_FLANGE");
        assertThat(plSo.name()).isEqualTo("平焊法兰(PL/SO)");

        ErpPricingItemParser.ParsedFields wn = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("MID_PRESSURE")
                .groupName("三、中压304电弧焊")
                .itemCode("ZY-0133")
                .itemName("法兰")
                .spec("中压不锈钢法兰（WN)电弧焊直径25mm内")
                .material("304")
                .build());
        assertThat(wn.category()).isEqualTo("MID_PRESSURE_FLANGE");
        assertThat(wn.name()).isEqualTo("对焊法兰(WN)");
        assertThat(wn.material()).isEqualTo("不锈钢");
        assertThat(wn.materialGrade()).isEqualTo("304");
        assertThat(wn.dn()).isEqualTo("25mm");
    }

    @Test
    void parse_fjs0130_nonMetalAlwaysLowPressure() {
        ErpPricingItemParser.ParsedFields res = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("NON_METAL")
                .groupName("三、低压PP热风焊连接")
                .itemCode("FJS-0130")
                .itemName("管件")
                .spec("PP管弯头、三通热风焊直径50mm内")
                .material("PP")
                .build());
        assertThat(res.category()).isEqualTo("LOW_PRESSURE_FITTING");
        assertThat(res.specMode()).isEqualTo("STANDARD");
        assertThat(res.name()).isEqualTo("弯头三通");
        assertThat(res.material()).isEqualTo("PP");
        assertThat(res.materialGrade()).isEqualTo("PP");
        assertThat(res.connMethod()).isEqualTo("热风焊");
        assertThat(res.dn()).isEqualTo("50mm");
    }

    @Test
    void parse_dySpecialItems_jacketPipeTakeMaxDn_radiographyAndSupportToOther() {
        ErpPricingItemParser.ParsedFields jacket = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("LOW_PRESSURE")
                .itemCode("DY-0301")
                .itemName("夹套管")
                .spec("低压不锈钢氩电联焊直径65/100mm内")
                .material("316L")
                .build());
        assertThat(jacket.category()).isEqualTo("LOW_PRESSURE_PIPE");
        assertThat(jacket.specMode()).isEqualTo("STANDARD");
        assertThat(jacket.dn()).isEqualTo("100mm");
        assertThat(jacket.connMethod()).isEqualTo("氩电联焊");
        assertThat(jacket.material()).isEqualTo("不锈钢");
        assertThat(jacket.materialGrade()).isEqualTo("316L");
        assertThat(jacket.description()).isEqualTo("夹套管-低压不锈钢氩电联焊直径65/100mm内");

        ErpPricingItemParser.ParsedFields xray = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("LOW_PRESSURE")
                .itemCode("DY-0302")
                .itemName("x光射线拍片")
                .build());
        assertThat(xray.category()).isEqualTo("OTHER");
        assertThat(xray.specMode()).isEqualTo("CUSTOM");

        ErpPricingItemParser.ParsedFields support = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("LOW_PRESSURE")
                .itemCode("DY-0303")
                .itemName("管道支架")
                .spec("型钢制作、安装、除锈刷油1底1面")
                .material("Q235b")
                .build());
        assertThat(support.category()).isEqualTo("OTHER");
        assertThat(support.specMode()).isEqualTo("CUSTOM");
        assertThat(support.material()).isEqualTo("碳钢");
        assertThat(support.materialGrade()).isEqualTo("Q235B");
    }

    @Test
    void parse_otherUpvcToLowPressure_and_electricEquipmentCustom() {
        ErpPricingItemParser.ParsedFields upvcPipe = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("OTHER")
                .itemCode("QT-0012")
                .itemName("UPVC管道")
                .spec("DN50")
                .material("UPVC")
                .build());
        assertThat(upvcPipe.category()).isEqualTo("LOW_PRESSURE_PIPE");
        assertThat(upvcPipe.specMode()).isEqualTo("STANDARD");
        assertThat(upvcPipe.dn()).isEqualTo("50mm");

        ErpPricingItemParser.ParsedFields upvcTee = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("OTHER")
                .itemCode("QT-0013")
                .itemName("UPVC三通")
                .spec("DN50")
                .material("UPVC")
                .build());
        assertThat(upvcTee.category()).isEqualTo("LOW_PRESSURE_FITTING");
        assertThat(upvcTee.specMode()).isEqualTo("STANDARD");

        ErpPricingItemParser.ParsedFields valve = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("ELECTRIC_INSTRUMENT")
                .itemCode("DQYB-0001")
                .itemName("电动调节阀门")
                .spec("PN16 DN15 防爆")
                .material("WCB")
                .build());
        assertThat(valve.category()).isEqualTo("ELECTRIC_INSTRUMENT");
        assertThat(valve.specMode()).isEqualTo("CUSTOM");

        ErpPricingItemParser.ParsedFields equip = ErpPricingItemParser.parse(ErpBoqItemDO.builder()
                .category("EQUIPMENT")
                .itemCode("SB-0001")
                .itemName("换热器")
                .material("304")
                .build());
        assertThat(equip.category()).isEqualTo("EQUIPMENT");
        assertThat(equip.specMode()).isEqualTo("CUSTOM");
    }

}
