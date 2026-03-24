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
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class ExcelUtil {

    private static final DateTimeFormatter[] DATE_PATTERNS = new DateTimeFormatter[] {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    };

    private ExcelUtil() {
    }

    public static byte[] eventTemplate() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("事件导入模板");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("事件描述");
            header.createCell(1).setCellValue("量化值");
            header.createCell(2).setCellValue("责任人账号");
            header.createCell(3).setCellValue("日期(yyyy-MM-dd 或 yyyy/MM/dd)");
            header.createCell(4).setCellValue("分类");
            header.createCell(5).setCellValue("事件类型(正面事件/负面事件)");

            Row sample1 = sheet.createRow(1);
            sample1.createCell(0).setCellValue("主动加班完成专项任务");
            sample1.createCell(1).setCellValue("5");
            sample1.createCell(2).setCellValue("staff_run_a");
            sample1.createCell(3).setCellValue("2026-02-13");
            sample1.createCell(4).setCellValue("担当作为");
            sample1.createCell(5).setCellValue("正面事件");

            Row sample2 = sheet.createRow(2);
            sample2.createCell(0).setCellValue("服务投诉处理不及时");
            sample2.createCell(1).setCellValue("-8");
            sample2.createCell(2).setCellValue("staff_maint_a");
            sample2.createCell(3).setCellValue("2026/02/17");
            sample2.createCell(4).setCellValue("纪律作风");
            sample2.createCell(5).setCellValue("负面事件");

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AppException(500, "生成事件模板失败");
        }
    }

    public static byte[] userTemplate() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("用户导入模板");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("用户名");
            header.createCell(1).setCellValue("密码");
            header.createCell(2).setCellValue("姓名");
            header.createCell(3).setCellValue("角色(ROOT_ADMIN/BRANCH_ADMIN/DEPT_LEADER/STAFF)");
            header.createCell(4).setCellValue("党支部");
            header.createCell(5).setCellValue("科室");

            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("staff_run_b");
            sample.createCell(1).setCellValue("123456");
            sample.createCell(2).setCellValue("普通员工丁");
            sample.createCell(3).setCellValue("STAFF");
            sample.createCell(4).setCellValue("技术保障部党总支");
            sample.createCell(5).setCellValue("运行保障室");

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AppException(500, "生成用户模板失败");
        }
    }

    public static List<EventImportRow> readEvents(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = lowerName(file);

        if (name.endsWith(".csv")) {
            return readEventsFromCsvBytes(bytes);
        }

        try {
            return readEventsFromExcelBytes(bytes);
        } catch (AppException ex) {
            if (looksLikeLoginJson(bytes)) {
                throw new AppException(400, "上传文件不是Excel，可能是登录失效导致下载到了登录返回内容，请重新登录后再下载模板");
            }
            if (looksLikeText(bytes)) {
                return readEventsFromCsvBytes(bytes);
            }
            throw ex;
        }
    }

    public static List<UserImportRow> readUsers(MultipartFile file) {
        byte[] bytes = readBytes(file);
        String name = lowerName(file);

        if (name.endsWith(".csv")) {
            return readUsersFromCsvBytes(bytes);
        }

        try {
            return readUsersFromExcelBytes(bytes);
        } catch (AppException ex) {
            if (looksLikeLoginJson(bytes)) {
                throw new AppException(400, "上传文件不是Excel，可能是登录失效导致下载到了登录返回内容，请重新登录后再下载模板");
            }
            if (looksLikeText(bytes)) {
                return readUsersFromCsvBytes(bytes);
            }
            throw ex;
        }
    }

    private static String lowerName(MultipartFile file) {
        return file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0) {
                throw new AppException(400, "上传文件为空");
            }
            return bytes;
        } catch (IOException e) {
            throw new AppException(400, "读取上传文件失败");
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

    private static List<EventImportRow> readEventsFromCsvBytes(byte[] bytes) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            List<EventImportRow> rows = new ArrayList<>();
            String line;
            boolean first = true;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (first) {
                    first = false;
                    continue;
                }
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split(",");
                if (parts.length < 6) {
                    throw new AppException(400, "CSV第" + lineNo + "行列数不足，至少需要6列");
                }
                EventImportRow row = new EventImportRow();
                row.description = parts[0].trim();
                row.scoreDelta = parseDouble(parts[1], 0);
                row.ownerUsername = parts[2].trim();
                row.occurredAt = parseDateText(parts[3].trim(), lineNo);
                row.categoryName = parts[4].trim();
                row.eventType = parts[5].trim();
                rows.add(row);
            }
            return rows;
        } catch (IOException e) {
            throw new AppException(400, "读取CSV失败");
        }
    }

    private static List<UserImportRow> readUsersFromCsvBytes(byte[] bytes) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            List<UserImportRow> rows = new ArrayList<>();
            String line;
            boolean first = true;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (first) {
                    first = false;
                    continue;
                }
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split(",");
                if (parts.length < 6) {
                    throw new AppException(400, "CSV第" + lineNo + "行列数不足，至少需要6列");
                }
                UserImportRow row = new UserImportRow();
                row.username = parts[0].trim();
                row.password = parts[1].trim();
                row.name = parts[2].trim();
                try {
                    row.role = Role.valueOf(parts[3].trim());
                } catch (Exception ex) {
                    throw new AppException(400, "CSV第" + lineNo + "行角色无效，请使用 ROOT_ADMIN/BRANCH_ADMIN/DEPT_LEADER/STAFF");
                }
                row.branch = parts[4].trim();
                row.dept = parts[5].trim();
                rows.add(row);
            }
            return rows;
        } catch (IOException e) {
            throw new AppException(400, "读取CSV失败");
        }
    }

    private static List<EventImportRow> readEventsFromExcelBytes(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            List<EventImportRow> rows = new ArrayList<>();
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
                EventImportRow item = new EventImportRow();
                item.description = text(row.getCell(0));
                item.scoreDelta = parseDouble(text(row.getCell(1)), 0);
                item.ownerUsername = text(row.getCell(2));
                item.occurredAt = readDate(row.getCell(3), rowNo);
                item.categoryName = text(row.getCell(4));
                item.eventType = text(row.getCell(5));
                rows.add(item);
            }
            return rows;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(400, "读取Excel失败：" + normalizeExcelError(e));
        }
    }

    private static List<UserImportRow> readUsersFromExcelBytes(byte[] bytes) {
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
                    item.role = Role.valueOf(text(row.getCell(3)));
                } catch (Exception ex) {
                    throw new AppException(400, "Excel第" + rowNo + "行角色无效，请使用 ROOT_ADMIN/BRANCH_ADMIN/DEPT_LEADER/STAFF");
                }
                item.branch = text(row.getCell(4));
                item.dept = text(row.getCell(5));
                rows.add(item);
            }
            return rows;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(400, "读取Excel失败：" + normalizeExcelError(e));
        }
    }

    private static LocalDate readDate(Cell cell, int rowNo) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            throw new AppException(400, "Excel第" + rowNo + "行日期为空");
        }

        if (cell.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
            double num = cell.getNumericCellValue();
            if (num > 20000 && num < 80000) {
                return DateUtil.getJavaDate(num).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
            throw new AppException(400, "Excel第" + rowNo + "行日期格式无效");
        }

        String raw = text(cell);
        return parseDateText(raw, rowNo);
    }

    private static LocalDate parseDateText(String raw, int rowNo) {
        String text = raw == null ? "" : raw.trim();
        if (text.isBlank()) {
            throw new AppException(400, "第" + rowNo + "行日期为空");
        }
        for (DateTimeFormatter fmt : DATE_PATTERNS) {
            try {
                return LocalDate.parse(text, fmt);
            } catch (DateTimeParseException ignore) {
            }
        }
        throw new AppException(400, "第" + rowNo + "行日期格式错误: " + text + "，请使用 yyyy-MM-dd 或 yyyy/MM/dd");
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

    private static String normalizeExcelError(Exception ex) {
        Throwable cause = ex;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String raw = cause.getMessage() == null ? "" : cause.getMessage();
        String lower = raw.toLowerCase();

        if (lower.contains("truncated zip file") || lower.contains("zip end header not found")) {
            return "Excel文件已损坏或下载不完整，请重新下载模板后再导入";
        }
        if (lower.contains("not a zip archive") || lower.contains("invalid header signature")) {
            return "文件格式不正确，请上传xlsx或csv文件";
        }
        if (lower.contains("premature end of file")) {
            return "文件内容不完整，请重新导出后再上传";
        }
        if (lower.contains("office xml file") || lower.contains("notoffice")) {
            return "文件不是有效的Excel格式，请使用系统模板";
        }
        return "文件格式不正确或内容不完整，请检查模板后重试";
    }
}
