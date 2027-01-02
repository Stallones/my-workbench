package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.erp.construction.framework.mybatis.ErpEncryptTypeHandler;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 工人档案 DO
 *
 * idCard、mobile、bankAccount 使用 {@link ErpEncryptTypeHandler} 加密落库；
 * idCardHash 存 SHA-256 十六进制，用于唯一校验，禁止返回前端。
 */
@TableName(value = "erp_worker", autoResultMap = true)
@KeySequence("erp_worker_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpWorkerDO extends BaseDO {

    /**
     * 工人编号
     */
    @TableId
    private Long id;
    /**
     * 工人工号
     */
    private String no;
    /**
     * 姓名
     */
    private String name;
    /**
     * 身份证号（加密存储）
     */
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String idCard;
    /**
     * 身份证号 SHA-256 十六进制，用于唯一校验
     */
    private String idCardHash;
    /**
     * 手机号（加密存储）
     */
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String mobile;
    /**
     * 工种编号
     *
     * 关联 {@link ErpWorkTypeDO#getId()}
     */
    private Long workTypeId;
    /**
     * 默认班组编号（已退役，仅保留历史列，不再读写）
     *
     * 关联 {@link ErpTeamDO#getId()}
     */
    private Long defaultTeamId;
    /**
     * 默认日工价，单位：元/天，为空表示回退工种默认日工价
     */
    private BigDecimal defaultDailyWage;
    /**
     * 计薪方式：DAILY 按日记工，MONTHLY 固定月薪
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkerPayModeEnum}
     */
    private String payMode;
    /**
     * 默认月薪，单位：元/月；MONTHLY 必填且 > 0，DAILY 可为空
     */
    private BigDecimal defaultMonthlySalary;
    /**
     * 开户行
     */
    private String bankName;
    /**
     * 开户支行全称
     */
    private String bankBranchName;
    /**
     * 开户省份
     */
    private String bankProvince;
    /**
     * 开户城市/地区
     */
    private String bankCity;
    /**
     * 联行号（CNAPS）
     */
    private String bankUnionNo;
    /**
     * 银行卡号（加密存储）
     */
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String bankAccount;
    /**
     * 开户名
     */
    private String bankAccountName;
    /**
     * 个税类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.TaxTypeEnum}
     */
    private String taxType;
    /**
     * 入场日期
     */
    private LocalDate entryDate;
    /**
     * 退场日期
     */
    private LocalDate leaveDate;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
