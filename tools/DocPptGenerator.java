import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

public class DocPptGenerator {

    public static void main(String[] args) throws Exception {
        Path docsDir = Path.of("docs");
        Files.createDirectories(docsDir);

        Path docxPath = docsDir.resolve("作风量化系统软件说明书.docx");
        Path pptxPath = docsDir.resolve("作风量化系统介绍.pptx");

        generateDocx(docxPath);
        generatePptx(pptxPath);

        System.out.println("DOCX: " + docxPath.toAbsolutePath());
        System.out.println("PPTX: " + pptxPath.toAbsolutePath());
    }

    private static void generateDocx(Path output) throws Exception {
        try (XWPFDocument doc = new XWPFDocument()) {
            addDocTitle(doc, "作风量化系统软件说明书");
            addDocMeta(doc, "文档版本：V1.0");
            addDocMeta(doc, "生成日期：" + LocalDate.now());

            addHeading(doc, "1. 系统概述");
            addParagraph(doc, "作风量化系统用于对一线员工与管理者的作风事件进行标准化记录、规则化判定、可视化分析与预警处置，形成“规则维护-事件录入-分析预警-阶段总结”的闭环管理。系统支持网页端使用，并提供 Excel 批量导入能力。", false);

            addHeading(doc, "2. 角色与权限");
            addBullet(doc, "党总支管理员（root）：管理全部数据与规则，可维护管理者规则和一线规则，可查看全局统计与阶段总结。", false);
            addBullet(doc, "科室管理员（branch）：管理所属科室的一线相关数据，可维护所属科室规则，处理本范围业务。", false);
            addBullet(doc, "科室领导/普通员工：以查看和个人相关功能为主，权限受科室与角色限制。", false);

            addHeading(doc, "3. 功能模块说明");
            addBullet(doc, "一线作风动态：展示一线人员趋势、事件分布、行为动态分析与排行。", false);
            addBullet(doc, "一线事件管理：支持手工录入、编辑、删除、Excel 批量导入。", false);
            addBullet(doc, "管理者作风动态：展示管理者趋势、事件分布、行为分析与排行。", false);
            addBullet(doc, "管理者事件管理：支持管理者事件的增删改查与 Excel 批量导入。", false);
            addBullet(doc, "事件规则管理：按“一线/管理者 + 正面问题/苗头问题”维护规则；支持手动录入和模板导入。", false);
            addBullet(doc, "告警中心：按阈值识别预警对象，支持状态流转（待处理、处理中、已处理、已复核）。", false);
            addBullet(doc, "查询分析：按人员、时间、事件性质等维度检索与统计。", false);
            addBullet(doc, "阶段总结：按时间范围生成阶段性总结，并可导出文档。", false);
            addBullet(doc, "系统管理：用户管理、模板下载、年度分数结转等后台能力。", false);

            addHeading(doc, "4. 规则与事件录入逻辑");
            addBullet(doc, "规则来源：支持模板导入与手工维护；模板变化时可重新上传。", true);
            addBullet(doc, "导入策略：规则文件每次上传时，先清空对应规则表，再按行读取导入。", true);
            addBullet(doc, "事件录入：选择序号1（大类目）后联动序号2（小类目），自动显示识别场景与考核指标。", true);
            addBullet(doc, "量化值填写：系统提示量化参考值，最终量化值由录入人手工输入。", true);

            addHeading(doc, "5. Excel 导入模板说明");
            addParagraph(doc, "事件导入模板（当前版本）建议字段：", false);
            addBullet(doc, "描述", true);
            addBullet(doc, "量化值", true);
            addBullet(doc, "责任人账号", true);
            addBullet(doc, "日期(yyyy-MM-dd)", true);
            addBullet(doc, "事件性质(正面问题/苗头问题)", true);
            addBullet(doc, "序号1（大类目）", true);
            addBullet(doc, "序号2（小类目，整数）", true);
            addParagraph(doc, "说明：序号2使用整数，不再使用 1.1 形式。系统对旧模板保持兼容，但建议统一使用最新版模板。", false);

            addHeading(doc, "6. 部署与运行（IDEA）");
            addBullet(doc, "JDK：使用 Java 17。", false);
            addBullet(doc, "运行方式：IDEA 直接运行主类 com.zuo.ZuoApplication。", false);
            addBullet(doc, "访问地址：http://localhost:8080。", false);
            addBullet(doc, "打包方式：Gradle 执行 clean bootJar -x test，产物在 build/libs。", false);

            addHeading(doc, "7. 使用建议");
            addBullet(doc, "上线前先导入规则模板并核对“序号1/序号2”映射是否正确。", false);
            addBullet(doc, "优先用模板下载功能获取最新导入模板，避免历史格式差异。", false);
            addBullet(doc, "管理员定期执行阶段总结，结合预警列表进行闭环治理。", false);

            addHeading(doc, "8. 版本信息");
            addParagraph(doc, "当前文档基于系统功能配置生成，适用于内部培训、验收汇报与运维交接。", false);

            try (FileOutputStream out = new FileOutputStream(output.toFile())) {
                doc.write(out);
            }
        }
    }

    private static void generatePptx(Path output) throws Exception {
        try (XMLSlideShow ppt = new XMLSlideShow()) {
            ppt.setPageSize(new Dimension(1366, 768));

            addSlide(ppt, "作风量化系统介绍", List.of(
                    "汇报对象：项目管理与业务管理部门",
                    "内容涵盖：功能说明、流程机制、应用价值"
            ));

            addSlide(ppt, "一、建设目标", List.of(
                    "建立标准化事件管理机制",
                    "实现规则驱动的作风事件判定",
                    "形成可视化分析与预警闭环",
                    "提升阶段治理与复盘效率"
            ));

            addSlide(ppt, "二、系统总体架构", List.of(
                    "数据层：用户、事件、规则、告警、系统配置",
                    "业务层：事件录入、规则管理、统计分析、总结导出",
                    "展示层：一线作风动态、管理者作风动态、管理后台"
            ));

            addSlide(ppt, "三、角色与权限", List.of(
                    "党总支管理员：管理全局，维护管理者/一线规则",
                    "科室管理员：管理所属科室数据与规则",
                    "科室领导/普通员工：按范围查看与使用"
            ));

            addSlide(ppt, "四、核心功能模块", List.of(
                    "一线作风动态、一线事件管理",
                    "管理者作风动态、管理者事件管理",
                    "事件规则管理、告警中心",
                    "查询分析、阶段总结、系统管理"
            ));

            addSlide(ppt, "五、规则管理机制", List.of(
                    "按对象拆分：一线规则与管理者规则",
                    "按性质拆分：正面问题与苗头问题",
                    "支持手工录入与模板导入",
                    "导入策略：清空对应规则表后再按行导入"
            ));

            addSlide(ppt, "六、事件录入与导入", List.of(
                    "录入时联动展示：序号1（大类目）与序号2（小类目）",
                    "自动回显：识别场景、考核指标、量化参考",
                    "量化值：由录入者手工输入",
                    "支持 Excel 批量导入（模板中文字段）"
            ));

            addSlide(ppt, "七、可视化分析与预警", List.of(
                    "趋势图：按时间观察人员/科室作风变化",
                    "事件分布：按规则条目观察占比",
                    "行为分析：按时间区间与范围进行对比",
                    "预警中心：状态流转与处置跟踪"
            ));

            addSlide(ppt, "八、阶段总结", List.of(
                    "支持按起止时间与管理范围汇总",
                    "输出关键指标、风险点、治理建议",
                    "可生成阶段性文档，支撑管理复盘"
            ));

            addSlide(ppt, "九、部署与运维", List.of(
                    "开发运行：IDEA + JDK17",
                    "打包发布：Gradle bootJar",
                    "模板管理：统一下载最新模板，减少导入错误",
                    "权限审计：按角色与科室范围控制"
            ));

            addSlide(ppt, "十、应用价值", List.of(
                    "统一标准：规则驱动，减少口径不一致",
                    "提升效率：录入、导入、查询、总结全流程在线化",
                    "强化治理：预警与阶段总结形成闭环",
                    "支撑决策：通过可视化趋势辅助管理判断"
            ));

            try (FileOutputStream out = new FileOutputStream(output.toFile())) {
                ppt.write(out);
            }
        }
    }

    private static void addDocTitle(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setBold(true);
        r.setFontSize(20);
        r.setFontFamily("Microsoft YaHei");
    }

    private static void addDocMeta(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setFontSize(11);
        r.setColor("666666");
        r.setFontFamily("Microsoft YaHei");
    }

    private static void addHeading(XWPFDocument doc, String text) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(220);
        p.setSpacingAfter(80);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setBold(true);
        r.setFontSize(14);
        r.setFontFamily("Microsoft YaHei");
    }

    private static void addParagraph(XWPFDocument doc, String text, boolean indent) {
        XWPFParagraph p = doc.createParagraph();
        if (indent) {
            p.setIndentationFirstLine(420);
        }
        p.setSpacingAfter(60);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setFontSize(12);
        r.setFontFamily("Microsoft YaHei");
    }

    private static void addBullet(XWPFDocument doc, String text, boolean indent) {
        XWPFParagraph p = doc.createParagraph();
        if (indent) {
            p.setIndentationLeft(420);
        }
        p.setSpacingAfter(40);
        XWPFRun r = p.createRun();
        r.setText("• " + text);
        r.setFontSize(12);
        r.setFontFamily("Microsoft YaHei");
    }

    private static void addSlide(XMLSlideShow ppt, String title, List<String> bullets) {
        XSLFSlide slide = ppt.createSlide();

        XSLFTextBox titleBox = slide.createTextBox();
        titleBox.setAnchor(new Rectangle(56, 32, 1240, 90));
        XSLFTextParagraph tp = titleBox.addNewTextParagraph();
        XSLFTextRun tr = tp.addNewTextRun();
        tr.setText(title);
        tr.setFontFamily("Microsoft YaHei");
        tr.setFontSize(40.0);
        tr.setBold(true);
        tr.setFontColor(new Color(0x1D, 0x4E, 0xD8));

        XSLFTextBox bodyBox = slide.createTextBox();
        bodyBox.setAnchor(new Rectangle(88, 140, 1180, 560));
        boolean first = true;
        for (String line : bullets) {
            XSLFTextParagraph p = first ? bodyBox.addNewTextParagraph() : bodyBox.addNewTextParagraph();
            p.setBullet(true);
            p.setLeftMargin(24.0);
            p.setIndent(14.0);
            p.setSpaceAfter(16.0);
            XSLFTextRun run = p.addNewTextRun();
            run.setText(line);
            run.setFontFamily("Microsoft YaHei");
            run.setFontSize(26.0);
            run.setFontColor(new Color(0x0F, 0x17, 0x2A));
            first = false;
        }
    }
}
