package com.zuo.app.util;

import com.zuo.app.dto.EventImportRow;
import com.zuo.app.dto.UserImportRow;
import com.zuo.app.model.AppException;
import com.zuo.app.model.Role;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ExcelUtil {

    private static final DateTimeFormatter[] DATE_PATTERNS = new DateTimeFormatter[] {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    };

    private static final String[] CATEGORY_POSITIVE_HEADERS = new String[] {
            "category", "type", "event", "item", "standard", "content",
            "\u7c7b\u522b", "\u5206\u7c7b", "\u4e8b\u4ef6", "\u4e8b\u9879", "\u6807\u51c6", "\u4f5c\u98ce"
    };
    private static final String[] CATEGORY_NEGATIVE_HEADERS = new String[] {
            "score", "point", "weight", "index", "order", "date", "month", "year",
            "\u5206\u503c", "\u5f97\u5206", "\u8bc4\u5206", "\u6743\u91cd", "\u5e8f\u53f7", "\u65e5\u671f", "\u6708\u4efd", "\u5e74\u5ea6"
    };
    private static final String[] LEVEL1_HEADER_HINTS = new String[] {
            "level1", "l1", "first", "\u4e00\u7ea7", "\u4e00\u7c7b", "\u5927\u7c7b"
    };
    private static final String[] LEVEL2_HEADER_HINTS = new String[] {
            "level2", "l2", "second", "\u4e8c\u7ea7", "\u4e8c\u7c7b"
    };
    private static final String[] LEVEL3_HEADER_HINTS = new String[] {
            "level3", "l3", "third", "\u4e09\u7ea7", "\u4e09\u7c7b", "\u5b50\u7c7b"
    };
    private static final String[] RULE_MAJOR_HEADER_HINTS = new String[] {
            "seq1", "\u5e8f\u53f71", "\u5927\u7c7b", "\u5927\u7c7b\u76ee", "\u4e00\u7ea7", "\u4e00\u7ea7\u7c7b\u76ee", "\u4e00\u7ea7\u5206\u7c7b"
    };
    private static final String[] RULE_MINOR_HEADER_HINTS = new String[] {
            "seq2", "\u5e8f\u53f72", "\u5c0f\u7c7b", "\u5c0f\u7c7b\u76ee", "\u4e8c\u7ea7", "\u4e8c\u7ea7\u7c7b\u76ee", "\u4e8c\u7ea7\u5206\u7c7b"
    };
    private static final String[] RULE_SCENE_HEADER_HINTS = new String[] {
            "\u8bc6\u522b\u573a\u666f", "\u573a\u666f", "scene", "identify"
    };
    private static final String[] RULE_INDICATOR_HEADER_HINTS = new String[] {
            "\u8003\u6838\u6307\u6807", "\u6307\u6807", "indicator", "metric", "assessment"
    };
    private static final String[] RULE_SCORE_HINT_HEADER_HINTS = new String[] {
            "\u91cf\u5316\u503c", "\u5206\u503c", "\u5efa\u8bae\u5206", "\u6307\u6807\u503c", "score", "point"
    };

    private ExcelUtil() {
    }

    public static class CategoryTemplateRow {
        public final String level1;
        public final String level2;
        public final String level3;

        public CategoryTemplateRow(String level1, String level2, String level3) {
            this.level1 = level1;
            this.level2 = level2;
            this.level3 = level3;
        }
    }

    public static class EventRuleTemplateRow {
        public final String majorCategory;
        public final String minorCategory;
        public final String sceneText;
        public final String indicatorText;
        public final String scoreHint;

        public EventRuleTemplateRow(
                String majorCategory,
                String minorCategory,
                String sceneText,
                String indicatorText,
                String scoreHint
        ) {
            this.majorCategory = majorCategory;
            this.minorCategory = minorCategory;
            this.sceneText = sceneText;
            this.indicatorText = indicatorText;
            this.scoreHint = scoreHint;
        }
    }

    public static byte[] eventTemplate() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("events");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("\u63cf\u8ff0");
            header.createCell(1).setCellValue("\u91cf\u5316\u503c");
            header.createCell(2).setCellValue("\u8d23\u4efb\u4eba\u8d26\u53f7");
            header.createCell(3).setCellValue("\u65e5\u671f(yyyy-MM-dd \u6216 yyyy/MM/dd)");
            header.createCell(4).setCellValue("\u4e8b\u4ef6\u6027\u8d28(\u6b63\u9762\u95ee\u9898/\u82d7\u5934\u95ee\u9898)");
            header.createCell(5).setCellValue("\u5e8f\u53f71\uff08\u5927\u7c7b\u76ee\uff09");
            header.createCell(6).setCellValue("\u5e8f\u53f72\uff08\u5c0f\u7c7b\u76ee\uff09");

            Row sample1 = sheet.createRow(1);
            sample1.createCell(0).setCellValue("\u4e3b\u52a8\u53d1\u73b0\u5e76\u5904\u7f6e\u98ce\u9669");
            sample1.createCell(1).setCellValue("5");
            sample1.createCell(2).setCellValue("staff");
            sample1.createCell(3).setCellValue("2026-02-13");
            sample1.createCell(4).setCellValue("\u6b63\u9762\u95ee\u9898");
            sample1.createCell(5).setCellValue("1");
            sample1.createCell(6).setCellValue("1");

            Row sample2 = sheet.createRow(2);
            sample2.createCell(0).setCellValue("\u5904\u7f6e\u54cd\u5e94\u4e0d\u53ca\u65f6");
            sample2.createCell(1).setCellValue("-8");
            sample2.createCell(2).setCellValue("staff2");
            sample2.createCell(3).setCellValue("2026/02/17");
            sample2.createCell(4).setCellValue("\u82d7\u5934\u95ee\u9898");
            sample2.createCell(5).setCellValue("2");
            sample2.createCell(6).setCellValue("2");

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AppException(500, "Failed to generate event template");
        }
    }

    public static byte[] userTemplate() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("users");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("\u7528\u6237\u540d");
            header.createCell(1).setCellValue("\u5bc6\u7801");
            header.createCell(2).setCellValue("\u59d3\u540d");
            header.createCell(3).setCellValue("\u89d2\u8272(\u515a\u603b\u652f\u7ba1\u7406\u5458/\u79d1\u5ba4\u7ba1\u7406\u5458/\u79d1\u5ba4\u9886\u5bfc/\u666e\u901a\u5458\u5de5)");
            header.createCell(4).setCellValue("\u515a\u652f\u90e8");
            header.createCell(5).setCellValue("\u79d1\u5ba4");

            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("staff_new");
            sample.createCell(1).setCellValue("123456");
            sample.createCell(2).setCellValue("\u793a\u4f8b\u7528\u6237");
            sample.createCell(3).setCellValue("\u666e\u901a\u5458\u5de5");
            sample.createCell(4).setCellValue("\u6280\u672f\u4fdd\u969c\u90e8\u515a\u603b\u652f");
            sample.createCell(5).setCellValue("\u8fd0\u884c\u4fdd\u969c\u5ba4");

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AppException(500, "Failed to generate user template");
        }
    }

    public static List<EventImportRow> readEvents(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = lowerName(file);
        if (name.endsWith(".csv")) {
            return readEventsFromCsv(bytes);
        }
        try {
            return readEventsFromExcel(bytes);
        } catch (AppException ex) {
            if (looksLikeLoginJson(bytes)) {
                throw new AppException(400, "Uploaded content is not an Excel file. Please re-download template and try again.");
            }
            if (looksLikeText(bytes)) {
                return readEventsFromCsv(bytes);
            }
            throw ex;
        }
    }

    public static List<UserImportRow> readUsers(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = lowerName(file);
        if (name.endsWith(".csv")) {
            return readUsersFromCsv(bytes);
        }
        try {
            return readUsersFromExcel(bytes);
        } catch (AppException ex) {
            if (looksLikeLoginJson(bytes)) {
                throw new AppException(400, "Uploaded content is not an Excel file. Please re-download template and try again.");
            }
            if (looksLikeText(bytes)) {
                return readUsersFromCsv(bytes);
            }
            throw ex;
        }
    }

    public static List<CategoryTemplateRow> readCategoryStandards(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = lowerName(file);
        if (name.endsWith(".csv")) {
            return readCategoryFromCsv(bytes);
        }
        try {
            return readCategoryFromExcel(bytes);
        } catch (AppException ex) {
            if (looksLikeLoginJson(bytes)) {
                throw new AppException(400, "Uploaded content is not an Excel file. Please re-download template and try again.");
            }
            if (looksLikeText(bytes)) {
                return readCategoryFromCsv(bytes);
            }
            throw ex;
        }
    }

    public static List<EventRuleTemplateRow> readEventRules(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = lowerName(file);
        if (name.endsWith(".csv")) {
            return readEventRulesFromCsv(bytes);
        }
        try {
            return readEventRulesFromExcel(bytes);
        } catch (AppException ex) {
            if (looksLikeLoginJson(bytes)) {
                throw new AppException(400, "Uploaded content is not an Excel file. Please re-download template and try again.");
            }
            if (looksLikeText(bytes)) {
                return readEventRulesFromCsv(bytes);
            }
            throw ex;
        }
    }

    private static String lowerName(MultipartFile file) {
        return file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0) {
                throw new AppException(400, "Uploaded file is empty");
            }
            return bytes;
        } catch (IOException e) {
            throw new AppException(400, "Failed to read uploaded file");
        }
    }

    private static boolean looksLikeLoginJson(byte[] bytes) {
        String head = preview(bytes);
        return head.startsWith("{") && head.contains("success") && head.contains("message");
    }

    private static boolean looksLikeText(byte[] bytes) {
        String head = preview(bytes);
        return head.contains(",") || head.contains("\n") || head.startsWith("{") || head.startsWith("[");
    }

    private static String preview(byte[] bytes) {
        int len = Math.min(bytes.length, 256);
        return new String(bytes, 0, len, StandardCharsets.UTF_8).trim();
    }

    private static List<EventImportRow> readEventsFromCsv(byte[] bytes) {
        List<String[]> csvRows = readCsvRows(bytes);
        List<EventImportRow> rows = new ArrayList<>();
        boolean headerSkipped = false;
        for (int i = 0; i < csvRows.size(); i++) {
            int lineNo = i + 1;
            String[] parts = csvRows.get(i);
            if (isCsvRowBlank(parts)) {
                continue;
            }
            if (!headerSkipped) {
                headerSkipped = true;
                continue;
            }
            if (parts.length < 4) {
                throw new AppException(400, "CSV row " + lineNo + " has fewer than 4 columns");
            }
            EventImportRow row = new EventImportRow();
            row.description = readCsvCol(parts, 0).trim();
            row.scoreDelta = parseDouble(readCsvCol(parts, 1), 0);
            row.ownerUsername = readCsvCol(parts, 2).trim();
            row.occurredAt = parseDateText(readCsvCol(parts, 3).trim(), lineNo);
            String c4 = readCsvCol(parts, 4).trim();
            String c5 = readCsvCol(parts, 5).trim();
            String c6 = readCsvCol(parts, 6).trim();
            String c7 = readCsvCol(parts, 7).trim();
            if (parts.length >= 7 && looksLikeEventNature(c4)) {
                row.eventNature = c4;
                row.majorCategory = c5;
                row.minorCategory = c6;
                row.categoryName = c7;
            } else if (parts.length >= 7) {
                row.categoryLevel1 = c4;
                row.categoryLevel2 = c5;
                row.categoryLevel3 = c6;
                row.categoryName = c7;
            } else {
                row.categoryName = c4;
                row.eventType = c5;
            }
            rows.add(row);
        }
        return rows;
    }

    private static List<UserImportRow> readUsersFromCsv(byte[] bytes) {
        List<String[]> csvRows = readCsvRows(bytes);
        List<UserImportRow> rows = new ArrayList<>();
        boolean headerSkipped = false;
        for (int i = 0; i < csvRows.size(); i++) {
            int lineNo = i + 1;
            String[] parts = csvRows.get(i);
            if (isCsvRowBlank(parts)) {
                continue;
            }
            if (!headerSkipped) {
                headerSkipped = true;
                continue;
            }
            if (parts.length < 6) {
                throw new AppException(400, "CSV row " + lineNo + " has fewer than 6 columns");
            }

            UserImportRow row = new UserImportRow();
            row.username = readCsvCol(parts, 0).trim();
            row.password = readCsvCol(parts, 1).trim();
            row.name = readCsvCol(parts, 2).trim();
            try {
                row.role = parseRoleValue(readCsvCol(parts, 3).trim());
            } catch (Exception ex) {
                throw new AppException(400, "CSV row " + lineNo + " has invalid role");
            }
            row.branch = readCsvCol(parts, 4).trim();
            row.dept = readCsvCol(parts, 5).trim();
            rows.add(row);
        }
        return rows;
    }

    private static List<CategoryTemplateRow> readCategoryFromCsv(byte[] bytes) {
        List<String[]> allRows = readCsvRows(bytes);
        List<CategoryTemplateRow> rows = new ArrayList<>();
        if (allRows.size() < 3) {
            throw new AppException(400, "No category rows found in CSV");
        }
        int maxIndex = allRows.size() - 2;
        for (int i = 0; i < maxIndex; i++) {
            String[] l1Source = allRows.get(i + 2);
            String[] l23Source = allRows.get(i + 1);
            String level1 = normalizeTemplateCategoryValue(readCsvCol(l1Source, 0));
            String level2 = normalizeTemplateCategoryValue(readCsvCol(l23Source, 2));
            String level3 = normalizeTemplateCategoryValue(readCsvCol(l23Source, 3));
            if (!StringUtils.hasText(level1) && !StringUtils.hasText(level2) && !StringUtils.hasText(level3)) {
                continue;
            }
            rows.add(new CategoryTemplateRow(level1, level2, level3));
        }
        if (rows.isEmpty()) {
            throw new AppException(400, "No category rows found in CSV");
        }
        return rows;
    }

    private static List<EventRuleTemplateRow> readEventRulesFromCsv(byte[] bytes) {
        List<String[]> rows = readCsvRows(bytes);
        if (rows.isEmpty()) {
            throw new AppException(400, "No rule rows found in CSV");
        }
        return readEventRulesFromRows(rows);
    }

    private static List<EventImportRow> readEventsFromExcel(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            List<EventImportRow> rows = new ArrayList<>();
            Iterator<Row> it = sheet.rowIterator();
            if (it.hasNext()) {
                it.next();
            }

            while (it.hasNext()) {
                Row row = it.next();
                if (isRowEmpty(row, 8)) {
                    continue;
                }
                int rowNo = row.getRowNum() + 1;
                EventImportRow item = new EventImportRow();
                item.description = text(row.getCell(0));
                item.scoreDelta = parseDouble(text(row.getCell(1)), 0);
                item.ownerUsername = text(row.getCell(2));
                item.occurredAt = readDate(row.getCell(3), rowNo);
                String c4 = text(row.getCell(4));
                String c5 = text(row.getCell(5));
                String c6 = text(row.getCell(6));
                String c7 = text(row.getCell(7));
                if (looksLikeEventNature(c4)) {
                    item.eventNature = c4;
                    item.majorCategory = c5;
                    item.minorCategory = c6;
                    item.categoryName = c7;
                } else {
                    item.categoryLevel1 = c4;
                    item.categoryLevel2 = c5;
                    item.categoryLevel3 = c6;
                    item.categoryName = c7;
                    if (!StringUtils.hasText(item.categoryLevel1)
                            && !StringUtils.hasText(item.categoryLevel2)
                            && !StringUtils.hasText(item.categoryLevel3)) {
                        item.categoryName = c4;
                        item.eventType = c5;
                    }
                }
                rows.add(item);
            }
            return rows;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(400, "Failed to read Excel: " + normalizeExcelError(e));
        }
    }

    private static List<UserImportRow> readUsersFromExcel(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            List<UserImportRow> rows = new ArrayList<>();
            Iterator<Row> it = sheet.rowIterator();
            if (it.hasNext()) {
                it.next();
            }

            while (it.hasNext()) {
                Row row = it.next();
                if (isRowEmpty(row, 6)) {
                    continue;
                }
                int rowNo = row.getRowNum() + 1;
                UserImportRow item = new UserImportRow();
                item.username = text(row.getCell(0));
                item.password = text(row.getCell(1));
                item.name = text(row.getCell(2));
                try {
                    item.role = parseRoleValue(text(row.getCell(3)));
                } catch (Exception ex) {
                    throw new AppException(400, "Excel row " + rowNo + " has invalid role");
                }
                item.branch = text(row.getCell(4));
                item.dept = text(row.getCell(5));
                rows.add(item);
            }
            return rows;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(400, "Failed to read Excel: " + normalizeExcelError(e));
        }
    }

    private static List<CategoryTemplateRow> readCategoryFromExcel(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            List<CategoryTemplateRow> bestCandidate = new ArrayList<>();
            int bestScore = -1;

            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                Sheet sheet = wb.getSheetAt(i);
                List<CategoryTemplateRow> legacyRows = readCategoryFromSheetByLegacyLayout(sheet);
                int legacyScore = scoreCategoryRows(legacyRows);
                if (legacyScore > bestScore) {
                    bestCandidate = legacyRows;
                    bestScore = legacyScore;
                }
            }

            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                Sheet sheet = wb.getSheetAt(i);
                int[] columns = detectCategoryLevelColumns(sheet);
                if (columns == null) {
                    continue;
                }
                List<CategoryTemplateRow> rows = readCategoryFromSheetByColumns(sheet, columns[0], columns[1], columns[2]);
                int score = scoreCategoryRows(rows);
                if (score > bestScore) {
                    bestCandidate = rows;
                    bestScore = score;
                }
            }

            if (bestCandidate.isEmpty()) {
                throw new AppException(400, "No category rows found in Excel");
            }
            return bestCandidate;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(400, "Failed to read Excel: " + normalizeExcelError(e));
        }
    }

    private static List<EventRuleTemplateRow> readEventRulesFromExcel(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            List<EventRuleTemplateRow> bestRows = new ArrayList<>();
            int bestScore = -1;
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                Sheet sheet = wb.getSheetAt(i);
                List<String[]> rows = readSheetRows(sheet, 32);
                if (rows.isEmpty()) {
                    continue;
                }
                List<EventRuleTemplateRow> candidate = readEventRulesFromRows(rows);
                int score = scoreRuleRows(candidate);
                if (score > bestScore) {
                    bestRows = candidate;
                    bestScore = score;
                }
            }
            if (bestRows.isEmpty()) {
                throw new AppException(400, "No rule rows found in Excel");
            }
            return bestRows;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(400, "Failed to read Excel: " + normalizeExcelError(e));
        }
    }

    private static List<String[]> readSheetRows(Sheet sheet, int maxCols) {
        if (sheet == null) {
            return List.of();
        }
        List<String[]> rows = new ArrayList<>();
        int last = sheet.getLastRowNum();
        for (int rowIndex = 0; rowIndex <= last; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                rows.add(new String[0]);
                continue;
            }
            int scanCols = Math.max(maxCols, row.getLastCellNum());
            if (scanCols <= 0) {
                rows.add(new String[0]);
                continue;
            }
            String[] cols = new String[scanCols];
            for (int col = 0; col < scanCols; col++) {
                cols[col] = text(row.getCell(col));
            }
            rows.add(cols);
        }
        return rows;
    }

    private static List<EventRuleTemplateRow> readEventRulesFromRows(List<String[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        RuleColumnMapping mapping = detectRuleColumns(rows);
        int start = mapping.headerRow + 1;
        if (start < 0) {
            start = 0;
        }

        List<EventRuleTemplateRow> result = new ArrayList<>();
        String currentMajor = null;
        String currentMinor = null;
        for (int i = start; i < rows.size(); i++) {
            String[] row = rows.get(i);
            String major = normalizeRuleValue(readCsvCol(row, mapping.majorCol));
            String minor = normalizeRuleValue(readCsvCol(row, mapping.minorCol));
            String scene = normalizeRuleValue(readCsvCol(row, mapping.sceneCol));
            String indicator = normalizeRuleValue(readCsvCol(row, mapping.indicatorCol));
            String scoreHint = normalizeRuleValue(readCsvCol(row, mapping.scoreHintCol));

            if (major == null && minor == null && scene == null && indicator == null && scoreHint == null) {
                continue;
            }

            if (major != null) {
                currentMajor = major;
            }
            if (minor != null) {
                currentMinor = minor;
            }
            if (!StringUtils.hasText(currentMajor) || !StringUtils.hasText(currentMinor)) {
                continue;
            }
            if (!StringUtils.hasText(scene) && !StringUtils.hasText(indicator) && !StringUtils.hasText(scoreHint)) {
                continue;
            }
            if (looksLikeRuleHeaderRow(major, minor, scene, indicator, scoreHint)) {
                continue;
            }

            result.add(new EventRuleTemplateRow(currentMajor, currentMinor, scene, indicator, scoreHint));
        }
        return result;
    }

    private static boolean looksLikeRuleHeaderRow(String major, String minor, String scene, String indicator, String scoreHint) {
        return isRuleHeader(major, RULE_MAJOR_HEADER_HINTS)
                || isRuleHeader(minor, RULE_MINOR_HEADER_HINTS)
                || isRuleHeader(scene, RULE_SCENE_HEADER_HINTS)
                || isRuleHeader(indicator, RULE_INDICATOR_HEADER_HINTS)
                || isRuleHeader(scoreHint, RULE_SCORE_HINT_HEADER_HINTS);
    }

    private static int scoreRuleRows(List<EventRuleTemplateRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return -1;
        }
        int score = 0;
        Set<String> keySet = new LinkedHashSet<>();
        for (EventRuleTemplateRow row : rows) {
            if (row == null) {
                continue;
            }
            if (StringUtils.hasText(row.majorCategory) && StringUtils.hasText(row.minorCategory)) {
                keySet.add(row.majorCategory + "|" + row.minorCategory);
                score += 2;
            }
            if (StringUtils.hasText(row.sceneText)) {
                score++;
            }
            if (StringUtils.hasText(row.indicatorText)) {
                score++;
            }
        }
        return score + keySet.size() * 2;
    }

    private static RuleColumnMapping detectRuleColumns(List<String[]> rows) {
        int bestHeaderRow = -1;
        int bestScore = -1;
        RuleColumnMapping best = new RuleColumnMapping(-1, 0, 1, 2, 3, 4);
        int maxScanRows = Math.min(rows.size(), 30);
        for (int rowIndex = 0; rowIndex < maxScanRows; rowIndex++) {
            String[] row = rows.get(rowIndex);
            if (row == null || row.length == 0) {
                continue;
            }
            Integer majorCol = null;
            Integer minorCol = null;
            Integer sceneCol = null;
            Integer indicatorCol = null;
            Integer scoreHintCol = null;

            for (int col = 0; col < row.length; col++) {
                String value = normalizeRuleValue(readCsvCol(row, col));
                if (!StringUtils.hasText(value)) {
                    continue;
                }
                if (majorCol == null && isRuleHeader(value, RULE_MAJOR_HEADER_HINTS)) {
                    majorCol = col;
                }
                if (minorCol == null && isRuleHeader(value, RULE_MINOR_HEADER_HINTS)) {
                    minorCol = col;
                }
                if (sceneCol == null && isRuleHeader(value, RULE_SCENE_HEADER_HINTS)) {
                    sceneCol = col;
                }
                if (indicatorCol == null && isRuleHeader(value, RULE_INDICATOR_HEADER_HINTS)) {
                    indicatorCol = col;
                }
                if (scoreHintCol == null && isRuleHeader(value, RULE_SCORE_HINT_HEADER_HINTS)) {
                    scoreHintCol = col;
                }
            }

            int rowScore = 0;
            if (majorCol != null) {
                rowScore += 3;
            }
            if (minorCol != null) {
                rowScore += 3;
            }
            if (sceneCol != null) {
                rowScore += 2;
            }
            if (indicatorCol != null) {
                rowScore += 2;
            }
            if (scoreHintCol != null) {
                rowScore += 1;
            }
            if (rowScore > bestScore) {
                bestScore = rowScore;
                bestHeaderRow = rowIndex;
                best = new RuleColumnMapping(
                        bestHeaderRow,
                        majorCol == null ? 0 : majorCol,
                        minorCol == null ? 1 : minorCol,
                        sceneCol == null ? 2 : sceneCol,
                        indicatorCol == null ? 3 : indicatorCol,
                        scoreHintCol == null ? 4 : scoreHintCol
                );
            }
        }

        if (bestScore < 3) {
            return new RuleColumnMapping(-1, 0, 1, 2, 3, 4);
        }
        return best;
    }

    private static boolean isRuleHeader(String value, String[] hints) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        String normalized = normalizeHeaderToken(value);
        return containsAny(normalized, hints);
    }

    private static String normalizeRuleValue(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.replace('\u3000', ' ').trim();
        if (value.isBlank()) {
            return null;
        }
        value = value.replaceAll("\\s+", " ");
        if (value.length() > 500) {
            value = value.substring(0, 500);
        }
        return value;
    }

    private record RuleColumnMapping(
            int headerRow,
            int majorCol,
            int minorCol,
            int sceneCol,
            int indicatorCol,
            int scoreHintCol
    ) {
    }

    private static List<CategoryTemplateRow> readCategoryFromSheetByLegacyLayout(Sheet sheet) {
        if (sheet == null) {
            return List.of();
        }
        int lastRowNum = sheet.getLastRowNum();
        if (lastRowNum < 2) {
            return List.of();
        }

        List<CategoryTemplateRow> rows = new ArrayList<>();
        int maxIndex = lastRowNum - 1;
        for (int i = 0; i <= maxIndex; i++) {
            Row rowL1 = sheet.getRow(i + 2);
            Row rowL23 = sheet.getRow(i + 1);
            if (rowL1 == null && rowL23 == null) {
                continue;
            }
            String level1 = normalizeTemplateCategoryValue(text(rowL1 == null ? null : rowL1.getCell(0)));
            String level2 = normalizeTemplateCategoryValue(text(rowL23 == null ? null : rowL23.getCell(2)));
            String level3 = normalizeTemplateCategoryValue(text(rowL23 == null ? null : rowL23.getCell(3)));
            level1 = stripHeaderToken(level1, 1);
            level2 = stripHeaderToken(level2, 2);
            level3 = stripHeaderToken(level3, 3);
            if (!StringUtils.hasText(level1) && !StringUtils.hasText(level2) && !StringUtils.hasText(level3)) {
                continue;
            }
            rows.add(new CategoryTemplateRow(level1, level2, level3));
        }
        return rows;
    }

    private static int[] detectCategoryLevelColumns(Sheet sheet) {
        if (sheet == null) {
            return null;
        }
        int maxScanRow = Math.min(sheet.getLastRowNum(), 20);
        Integer level1Col = null;
        Integer level2Col = null;
        Integer level3Col = null;

        for (int rowIndex = 0; rowIndex <= maxScanRow; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            int maxScanCol = Math.min(row.getLastCellNum(), (short) 20);
            for (int col = 0; col < maxScanCol; col++) {
                String value = normalizeTemplateCategoryValue(text(row.getCell(col)));
                if (!StringUtils.hasText(value)) {
                    continue;
                }
                if (level1Col == null && isLevelHeader(value, 1)) {
                    level1Col = col;
                }
                if (level2Col == null && isLevelHeader(value, 2)) {
                    level2Col = col;
                }
                if (level3Col == null && isLevelHeader(value, 3)) {
                    level3Col = col;
                }
            }
            if (level1Col != null && level2Col != null && level3Col != null) {
                return new int[] { level1Col, level2Col, level3Col };
            }
        }

        Map<Integer, Integer> scoreByCol = new HashMap<>();
        int maxRow = Math.min(sheet.getLastRowNum(), 300);
        for (int rowIndex = 0; rowIndex <= maxRow; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            int maxScanCol = Math.min(row.getLastCellNum(), (short) 20);
            for (int col = 0; col < maxScanCol; col++) {
                String value = normalizeTemplateCategoryValue(text(row.getCell(col)));
                if (!StringUtils.hasText(value)) {
                    continue;
                }
                if (isLikelyCategoryData(value)) {
                    scoreByCol.put(col, scoreByCol.getOrDefault(col, 0) + 1);
                }
            }
        }

        List<Integer> sortedCols = scoreByCol.entrySet().stream()
                .filter(entry -> entry.getValue() >= 3)
                .sorted(Comparator
                        .comparing((Map.Entry<Integer, Integer> entry) -> entry.getValue(), Comparator.reverseOrder())
                        .thenComparing(Map.Entry::getKey, Comparator.naturalOrder()))
                .map(Map.Entry::getKey)
                .limit(3)
                .sorted()
                .toList();
        if (sortedCols.size() < 3) {
            return null;
        }
        return new int[] { sortedCols.get(0), sortedCols.get(1), sortedCols.get(2) };
    }

    private static List<CategoryTemplateRow> readCategoryFromSheetByColumns(Sheet sheet, int level1Col, int level2Col, int level3Col) {
        if (sheet == null) {
            return List.of();
        }
        List<CategoryTemplateRow> rows = new ArrayList<>();
        String currentLevel1 = null;
        int lastRowNum = sheet.getLastRowNum();
        for (int rowIndex = 0; rowIndex <= lastRowNum; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }

            String level1 = stripHeaderToken(normalizeTemplateCategoryValue(text(row.getCell(level1Col))), 1);
            String level2 = stripHeaderToken(normalizeTemplateCategoryValue(text(row.getCell(level2Col))), 2);
            String level3 = stripHeaderToken(normalizeTemplateCategoryValue(text(row.getCell(level3Col))), 3);

            if (!StringUtils.hasText(level1) && !StringUtils.hasText(level2) && !StringUtils.hasText(level3)) {
                continue;
            }
            if (StringUtils.hasText(level1)) {
                currentLevel1 = level1;
            }
            if (!StringUtils.hasText(currentLevel1)) {
                continue;
            }
            if (!StringUtils.hasText(level2) && !StringUtils.hasText(level3) && !StringUtils.hasText(level1)) {
                continue;
            }
            rows.add(new CategoryTemplateRow(level1, level2, level3));
        }
        return rows;
    }

    private static String stripHeaderToken(String value, int level) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return isLevelHeader(value, level) ? null : value;
    }

    private static boolean isLevelHeader(String value, int level) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        String normalized = normalizeHeaderToken(value);
        if (normalized.isBlank()) {
            return false;
        }
        return switch (level) {
            case 1 -> containsAny(normalized, LEVEL1_HEADER_HINTS);
            case 2 -> containsAny(normalized, LEVEL2_HEADER_HINTS);
            case 3 -> containsAny(normalized, LEVEL3_HEADER_HINTS);
            default -> false;
        };
    }

    private static String normalizeHeaderToken(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\-_/\\\\.:,;()\\[\\]{}]+", "");
    }

    private static boolean isLikelyCategoryData(String value) {
        String normalized = normalizeTemplateCategoryValue(value);
        if (!StringUtils.hasText(normalized)) {
            return false;
        }
        if (isLevelHeader(normalized, 1) || isLevelHeader(normalized, 2) || isLevelHeader(normalized, 3)) {
            return true;
        }
        return normalizeCategory(normalized) != null;
    }

    private static int scoreCategoryRows(List<CategoryTemplateRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return -1;
        }
        int level2Or3Count = 0;
        Set<String> level1Set = new LinkedHashSet<>();
        for (CategoryTemplateRow row : rows) {
            if (row == null) {
                continue;
            }
            if (StringUtils.hasText(row.level1)) {
                level1Set.add(row.level1);
            }
            if (StringUtils.hasText(row.level2) || StringUtils.hasText(row.level3)) {
                level2Or3Count++;
            }
        }
        if (level1Set.isEmpty()) {
            return -1;
        }
        return rows.size() + Math.min(level2Or3Count, 200) + level1Set.size() * 3;
    }

    private static String readCsvCol(String[] cols, int index) {
        if (cols == null || index < 0 || index >= cols.length) {
            return "";
        }
        return cols[index];
    }

    private static boolean isCsvRowBlank(String[] cols) {
        if (cols == null || cols.length == 0) {
            return true;
        }
        for (String col : cols) {
            if (StringUtils.hasText(col)) {
                return false;
            }
        }
        return true;
    }

    private static List<String[]> readCsvRows(byte[] bytes) {
        String content = new String(bytes, StandardCharsets.UTF_8);
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }
        List<String[]> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        int len = content.length();
        for (int i = 0; i < len; i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                if (inQuotes) {
                    if (i + 1 < len && content.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else if (cell.length() == 0) {
                    inQuotes = true;
                } else {
                    cell.append(ch);
                }
                continue;
            }
            if (!inQuotes && ch == ',') {
                currentRow.add(cell.toString().trim());
                cell.setLength(0);
                continue;
            }
            if (!inQuotes && (ch == '\n' || ch == '\r')) {
                if (ch == '\r' && i + 1 < len && content.charAt(i + 1) == '\n') {
                    i++;
                }
                currentRow.add(cell.toString().trim());
                cell.setLength(0);
                rows.add(currentRow.toArray(new String[0]));
                currentRow.clear();
                continue;
            }
            cell.append(ch);
        }
        if (cell.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(cell.toString().trim());
            rows.add(currentRow.toArray(new String[0]));
        }
        return rows;
    }

    private static String normalizeTemplateCategoryValue(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.replace('\u3000', ' ').trim();
        if (value.isBlank()) {
            return null;
        }
        return value.replaceAll("\\s+", " ");
    }

    private static List<Integer> detectCategoryColumns(String[] headers) {
        if (headers == null || headers.length == 0) {
            return List.of();
        }

        List<Integer> positive = new ArrayList<>();
        for (int i = 0; i < headers.length; i++) {
            String h = headers[i] == null ? "" : headers[i].trim();
            if (h.isBlank()) {
                continue;
            }
            if (containsAny(h, CATEGORY_NEGATIVE_HEADERS)) {
                continue;
            }
            if (containsAny(h, CATEGORY_POSITIVE_HEADERS)) {
                positive.add(i);
            }
        }
        if (!positive.isEmpty()) {
            return positive;
        }

        List<Integer> fallback = new ArrayList<>();
        for (int i = 0; i < headers.length; i++) {
            String h = headers[i] == null ? "" : headers[i].trim();
            if (h.isBlank()) {
                continue;
            }
            if (!containsAny(h, CATEGORY_NEGATIVE_HEADERS)) {
                fallback.add(i);
            }
        }
        return fallback;
    }

    private static void collectCategory(Set<String> categories, String raw) {
        String value = normalizeCategory(raw);
        if (value != null) {
            categories.add(value);
        }
    }

    private static String normalizeCategory(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.replace('\u3000', ' ').trim();
        if (value.isBlank()) {
            return null;
        }
        value = value.replaceAll("\\s+", " ");
        if (value.length() > 128) {
            value = value.substring(0, 128);
        }

        if (value.matches("^[-+]?\\d+(\\.\\d+)?$")) {
            return null;
        }

        String lower = value.toLowerCase(Locale.ROOT);
        if (containsAny(lower,
                "name", "person", "dept", "department", "remark", "total", "score", "date", "month", "year")) {
            return null;
        }
        if (containsAny(value,
                "\u59d3\u540d", "\u79d1\u5ba4", "\u90e8\u95e8", "\u5907\u6ce8", "\u5408\u8ba1", "\u603b\u5206", "\u65e5\u671f", "\u6708\u4efd", "\u5e74\u5ea6")) {
            return null;
        }
        return value;
    }

    private static boolean containsAny(String text, String... keywords) {
        if (text == null || text.isBlank()) {
            return false;
        }
        for (String keyword : keywords) {
            if (keyword != null && !keyword.isBlank() && text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static LocalDate readDate(Cell cell, int rowNo) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            throw new AppException(400, "Date is empty at row " + rowNo);
        }

        if (cell.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
            double num = cell.getNumericCellValue();
            if (num > 20000 && num < 80000) {
                return DateUtil.getJavaDate(num).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
            throw new AppException(400, "Invalid date format at row " + rowNo);
        }

        String raw = text(cell);
        return parseDateText(raw, rowNo);
    }

    private static LocalDate parseDateText(String raw, int rowNo) {
        String value = raw == null ? "" : raw.trim();
        if (value.isBlank()) {
            throw new AppException(400, "Date is empty at row " + rowNo);
        }
        for (DateTimeFormatter fmt : DATE_PATTERNS) {
            try {
                return LocalDate.parse(value, fmt);
            } catch (DateTimeParseException ignore) {
            }
        }
        throw new AppException(400, "Invalid date at row " + rowNo + ": " + value);
    }

    private static boolean isRowEmpty(Row row, int cells) {
        for (int i = 0; i < cells; i++) {
            if (!text(row.getCell(i)).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static String text(Cell cell) {
        if (cell == null) {
            return "";
        }
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> {
                double num = cell.getNumericCellValue();
                if (num == (long) num) {
                    yield String.valueOf((long) num);
                }
                yield String.valueOf(num);
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield cell.getStringCellValue().trim();
                } catch (Exception ex) {
                    yield cell.getCellFormula();
                }
            }
            default -> "";
        };
    }

    private static double parseDouble(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim());
        } catch (Exception ignore) {
            return fallback;
        }
    }

    private static Role parseRoleValue(String rawRole) {
        if (!StringUtils.hasText(rawRole)) {
            throw new IllegalArgumentException("empty role");
        }
        String value = rawRole.trim();
        String upper = value.toUpperCase(Locale.ROOT);
        if ("ROOT_ADMIN".equals(upper) || "ROOT ADMIN".equals(upper) || "\u515a\u603b\u652f\u7ba1\u7406\u5458".equals(value)) {
            return Role.ROOT_ADMIN;
        }
        if ("BRANCH_ADMIN".equals(upper) || "BRANCH ADMIN".equals(upper) || "\u79d1\u5ba4\u7ba1\u7406\u5458".equals(value)) {
            return Role.BRANCH_ADMIN;
        }
        if ("DEPT_LEADER".equals(upper) || "DEPT LEADER".equals(upper) || "\u79d1\u5ba4\u9886\u5bfc".equals(value)) {
            return Role.DEPT_LEADER;
        }
        if ("STAFF".equals(upper) || "\u666e\u901a\u5458\u5de5".equals(value) || "\u5458\u5de5".equals(value)) {
            return Role.STAFF;
        }
        return Role.valueOf(upper);
    }

    private static boolean looksLikeEventNature(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return "POSITIVE".equals(normalized)
                || "ALERT".equals(normalized)
                || "POS".equals(normalized)
                || "NEG".equals(normalized)
                || "\u6b63\u9762".equals(value.trim())
                || "\u6b63\u9762\u95ee\u9898".equals(value.trim())
                || "\u82d7\u5934".equals(value.trim())
                || "\u82d7\u5934\u95ee\u9898".equals(value.trim())
                || "\u8d1f\u9762".equals(value.trim())
                || "\u8d1f\u9762\u95ee\u9898".equals(value.trim());
    }

    private static String normalizeExcelError(Exception ex) {
        Throwable cause = ex;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String raw = cause.getMessage() == null ? "" : cause.getMessage();
        String lower = raw.toLowerCase(Locale.ROOT);

        if (lower.contains("truncated zip file") || lower.contains("zip end header not found")) {
            return "Excel file is damaged or incomplete";
        }
        if (lower.contains("not a zip archive") || lower.contains("invalid header signature")) {
            return "Uploaded content is not a valid Excel file";
        }
        if (lower.contains("premature end of file")) {
            return "File content is incomplete";
        }
        if (lower.contains("office xml file") || lower.contains("notoffice")) {
            return "The file format is not valid Excel";
        }
        return "Invalid file format or content";
    }
}

