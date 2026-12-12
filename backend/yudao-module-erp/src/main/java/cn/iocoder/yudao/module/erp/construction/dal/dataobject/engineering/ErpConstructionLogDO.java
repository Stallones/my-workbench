package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDate;

/**
 * 工程施工日志主表 DO
 */
@TableName("erp_construction_log")
@KeySequence("erp_construction_log_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpConstructionLogDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 所属项目编号
     */
    private Long projectId;
    /**
     * 施工日志编号/版号
     */
    private String logNo;
    /**
     * 施工日志日期
     */
    private LocalDate logDate;
    /**
     * 工程名称
     */
    private String engineeringName;
    /**
     * 施工单位
     */
    private String constructionUnit;
    /**
     * 施工人员人数
     */
    private Integer workerCount;
    /**
     * 管理人员人数
     */
    private Integer managerCount;
    /**
     * 施工机械
     */
    private String machineryDesc;
    /**
     * 天气多选（SUNNY,CLOUDY,RAINY,SNOWY 逗号分隔）
     */
    private String weatherTypes;
    /**
     * 最低气温（℃）
     */
    private String tempMin;
    /**
     * 最高气温（℃）
     */
    private String tempMax;
    /**
     * 当日到货材料设备摘要快照
     */
    private String dailyArrivalText;
    /**
     * 总体进度
     */
    private String overallProgress;
    /**
     * 今日工作完成情况
     */
    private String todayWorkSummary;
    /**
     * 明日工作计划
     */
    private String tomorrowWorkPlan;
    /**
     * 现场需协调解决事项及紧前工作
     */
    private String coordinationIssues;
    /**
     * 填报来源：MANUAL 人工 / AI 代填
     */
    private String sourceType;
    /**
     * 第 2 页材料汇总表启用的可选列编码（逗号分隔；NULL 兼容历史默认；空串表示无可选列）
     */
    private String materialOptionalColumns;
    /**
     * 备注
     */
    private String remark;

}
