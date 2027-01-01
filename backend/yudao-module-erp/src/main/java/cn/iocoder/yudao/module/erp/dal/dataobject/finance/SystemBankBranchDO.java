package cn.iocoder.yudao.module.erp.dal.dataobject.finance;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 银行支行/CNAPS 联行号参考字典 DO
 *
 * <p>公共参考表，不含多租户与逻辑删除字段，因此不继承 BaseDO；
 * 数据由外部脚本从 samelabs/cnaps 等公开源幂等导入。
 */
@TableName("system_bank_branch")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemBankBranchDO {

    /**
     * 12 位 CNAPS 联行号（主键）
     */
    @TableId(type = IdType.INPUT)
    private String cnapsCode;
    /**
     * 前 3 位行别代码
     */
    private String bankCode;
    /**
     * 归一化总行名称
     */
    private String bankName;
    /**
     * 开户省份
     */
    private String province;
    /**
     * 开户地级市/直管市/林区
     */
    private String city;
    /**
     * 支行全称
     */
    private String branchName;
    /**
     * 是否有效（最新导入批次中仍存在的网点）
     */
    private Boolean active;
    /**
     * 最后同步时间
     */
    private LocalDateTime updateTime;

}
