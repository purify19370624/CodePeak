package com.codeleap.problem.service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.codeleap.common.BizException;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.mapper.KnowledgeTagMapper;
import com.mybatisflex.core.query.QueryWrapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 基于静态模板动态注入当前知识点标签，下载后既可下拉选择也可手动填写多个标签。 */
@Service
public class ProblemImportTemplateService {

    private static final String TEMPLATE_RESOURCE = "problem-templates/problem-import-template.xlsx";
    private static final String OPTION_SHEET = "标签选项";
    private static final int BATCH_LAST_ROW = 502;

    private final KnowledgeTagMapper tagMapper;

    public ProblemImportTemplateService(KnowledgeTagMapper tagMapper) {
        this.tagMapper = tagMapper;
    }

    public byte[] generateTemplate() {
        List<String> tagNames = tagMapper.selectListByQuery(
                QueryWrapper.create().orderBy(KnowledgeTag::getId, true))
            .stream()
            .map(KnowledgeTag::getName)
            .filter(StringUtils::hasText)
            .map(String::strip)
            .distinct()
            .sorted()
            .toList();

        try (InputStream input = new ClassPathResource(TEMPLATE_RESOURCE).getInputStream();
             Workbook workbook = WorkbookFactory.create(input);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet batch = workbook.getSheet("批量填写");
            Sheet form = workbook.getSheet("填写模板");
            if (batch == null || form == null) {
                throw new BizException("题目导入模板缺少工作表");
            }

            removeTypeColumn(batch);
            removeTypeRow(form);
            int batchHeaderRow = updateBatchTagHeader(batch);
            int formTagRow = updateFormTagNote(form);
            updateBatchHintHeader(batch);
            updateFormHintNote(form);
            if (!tagNames.isEmpty()) {
                Sheet options = workbook.createSheet(OPTION_SHEET);
                for (int index = 0; index < tagNames.size(); index++) {
                    Row row = options.createRow(index);
                    row.createCell(0).setCellValue(tagNames.get(index));
                }
                workbook.setSheetHidden(workbook.getSheetIndex(options), true);

                if (batchHeaderRow >= 0) {
                    addTagValidation(batch, batchHeaderRow + 1, BATCH_LAST_ROW, tagColumn(batch, batchHeaderRow),
                        tagNames.size());
                }
                if (formTagRow >= 0) {
                    addTagValidation(form, formTagRow, formTagRow, 1, tagNames.size());
                }
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("题目导入模板生成失败，请稍后重试");
        }
    }

    private static int updateBatchTagHeader(Sheet batch) {
        int scanEnd = Math.min(batch.getLastRowNum(), 20);
        for (int rowIndex = 0; rowIndex <= scanEnd; rowIndex++) {
            Row row = batch.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            for (Cell cell : row) {
                if (cell.getCellType() == CellType.STRING && cell.getStringCellValue().startsWith("知识点标签")) {
                    replaceCellText(row, cell, "知识点标签（可下拉或手填，多个用；分隔）");
                    return rowIndex;
                }
            }
        }
        return -1;
    }

    /** 当前只支持编程题，下载模板时从静态工作簿移除旧版“题型”列。 */
    private static void removeTypeColumn(Sheet batch) {
        int scanEnd = Math.min(batch.getLastRowNum(), 20);
        for (int rowIndex = 0; rowIndex <= scanEnd; rowIndex++) {
            Row row = batch.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            for (Cell cell : row) {
                if (cell.getCellType() == CellType.STRING
                    && cell.getStringCellValue().startsWith("题型")) {
                    int removedColumn = cell.getColumnIndex();
                    int lastColumn = 0;
                    for (Row current : batch) {
                        lastColumn = Math.max(lastColumn, Math.max(0, current.getLastCellNum() - 1));
                    }
                    if (removedColumn < lastColumn) {
                        ((XSSFSheet) batch).shiftColumns(removedColumn + 1, lastColumn, -1);
                    }
                    for (Row current : batch) {
                        Cell trailing = current.getCell(lastColumn);
                        if (trailing != null) {
                            current.removeCell(trailing);
                        }
                    }
                    return;
                }
            }
        }
    }

    /** 表单填写模板同步移除“题型”行，旧模板上传仍由导入器兼容。 */
    private static void removeTypeRow(Sheet form) {
        for (int rowIndex = 0; rowIndex <= form.getLastRowNum(); rowIndex++) {
            Row row = form.getRow(rowIndex);
            Cell label = row == null ? null : row.getCell(0);
            if (label != null && label.getCellType() == CellType.STRING
                && label.getStringCellValue().startsWith("题型")) {
                int lastRow = form.getLastRowNum();
                form.removeRow(row);
                if (rowIndex < lastRow) {
                    form.shiftRows(rowIndex + 1, lastRow, -1);
                }
                return;
            }
        }
    }

    private static int updateFormTagNote(Sheet form) {
        for (int rowIndex = 0; rowIndex <= form.getLastRowNum(); rowIndex++) {
            Row row = form.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Cell label = row.getCell(0);
            if (label != null && label.getCellType() == CellType.STRING
                && label.getStringCellValue().startsWith("知识点标签")) {
                Cell note = row.getCell(2);
                if (note == null) {
                    note = row.createCell(2);
                    note.setCellValue("可下拉选择，也可手动填写多个标签，用中文分号“；”分隔；不存在的标签会自动创建。");
                } else {
                    replaceCellText(row, note, "可下拉选择，也可手动填写多个标签，用中文分号“；”分隔；不存在的标签会自动创建。");
                }
                return rowIndex;
            }
        }
        return -1;
    }

    private static void updateBatchHintHeader(Sheet batch) {
        int scanEnd = Math.min(batch.getLastRowNum(), 20);
        for (int rowIndex = 0; rowIndex <= scanEnd; rowIndex++) {
            Row row = batch.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            for (Cell cell : row) {
                if (cell.getCellType() != CellType.STRING) {
                    continue;
                }
                String value = cell.getStringCellValue();
                if (value.startsWith("渐进提示") || value.startsWith("解题提示")) {
                    replaceCellText(row, cell, "解题提示（每行一条，最多5条，可随时查看）");
                    return;
                }
            }
        }
    }

    private static void updateFormHintNote(Sheet form) {
        for (int rowIndex = 0; rowIndex <= form.getLastRowNum(); rowIndex++) {
            Row row = form.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Cell label = row.getCell(0);
            if (label == null || label.getCellType() != CellType.STRING) {
                continue;
            }
            String value = label.getStringCellValue();
            if (value.startsWith("渐进提示") || value.startsWith("解题提示")) {
                replaceCellText(row, label, "解题提示");
                Cell note = row.getCell(2);
                if (note == null) {
                    note = row.createCell(2);
                    note.setCellValue("每行一条，最多 5 条，每条最长 500 字；用户在刷题页可随时查看，不按提交次数逐级解锁。");
                } else {
                    replaceCellText(row, note, "每行一条，最多 5 条，每条最长 500 字；用户在刷题页可随时查看，不按提交次数逐级解锁。");
                }
                return;
            }
        }
    }

    private static int tagColumn(Sheet batch, int headerRow) {
        Row row = batch.getRow(headerRow);
        for (Cell cell : row) {
            if (cell.getCellType() == CellType.STRING
                && cell.getStringCellValue().startsWith("知识点标签")) {
                return cell.getColumnIndex();
            }
        }
        return -1;
    }

    /** POI 修改 openpyxl 共享字符串单元格时不生效，直接替换单元格并保留样式。 */
    private static void replaceCellText(Row row, Cell cell, String value) {
        int column = cell.getColumnIndex();
        CellStyle style = cell.getCellStyle();
        row.removeCell(cell);
        Cell replacement = row.createCell(column);
        replacement.setCellStyle(style);
        replacement.setCellValue(value);
    }

    private static void addTagValidation(Sheet sheet, int firstRow, int lastRow, int column, int tagCount) {
        if (column < 0 || firstRow > lastRow) {
            return;
        }
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidationConstraint constraint = helper.createFormulaListConstraint(
            "'" + OPTION_SHEET + "'!$A$1:$A$" + tagCount);
        CellRangeAddressList range = new CellRangeAddressList(firstRow, lastRow, column, column);
        DataValidation validation = helper.createValidation(constraint, range);
        validation.setEmptyCellAllowed(true);
        // 关闭强制错误提示，允许管理员手动填写下拉列表之外的新标签或用“；”拼接多个标签。
        validation.setShowErrorBox(false);
        validation.createPromptBox("知识点标签",
            "可下拉选择，也可手动填写多个标签，用中文分号“；”分隔；不存在的标签会自动创建。");
        sheet.addValidationData(validation);
    }
}
