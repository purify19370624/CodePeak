package com.codeleap.problem.service;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.codeleap.common.BizException;
import com.codeleap.problem.dto.ProblemImportResultVO;
import com.codeleap.problem.dto.ProblemSaveRequest;
import com.codeleap.problem.dto.TagSaveRequest;
import com.codeleap.problem.dto.TemplateItem;
import com.codeleap.problem.dto.TestCaseRequest;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.mapper.KnowledgeTagMapper;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/** 解析管理员上传的题目 Excel，校验通过后一次事务创建多个题目草稿。 */
@Service
public class ProblemExcelImportService {

    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final int MAX_PROBLEMS = 200;
    private static final int MAX_ERRORS = 30;

    private static final List<String> LANGUAGES = List.of("cpp", "java", "python", "rust", "javascript");
    private static final Map<String, String> LANGUAGE_NAMES = Map.of(
        "cpp", "C++", "java", "Java", "python", "Python", "rust", "Rust", "javascript", "JavaScript");

    private static final String TITLE = "title";
    private static final String DIFFICULTY = "difficulty";
    private static final String SKILL_CATEGORY = "skillCategory";
    private static final String TAGS = "tags";
    private static final String DESCRIPTION = "description";
    private static final String INPUT_DESC = "inputDesc";
    private static final String OUTPUT_DESC = "outputDesc";
    private static final String SAMPLE_INPUT = "sampleInput";
    private static final String SAMPLE_OUTPUT = "sampleOutput";
    private static final String TIME_COMPLEXITY = "timeComplexity";
    private static final String SPACE_COMPLEXITY = "spaceComplexity";
    private static final String TIME_LIMIT = "timeLimitMs";
    private static final String MEMORY_LIMIT = "memoryLimitMb";
    private static final String REFERENCE_ANSWER = "referenceAnswer";
    private static final String HINTS = "hints";
    private static final String TEMPLATE_CPP = "templateCpp";
    private static final String TEMPLATE_JAVA = "templateJava";
    private static final String TEMPLATE_PYTHON = "templatePython";
    private static final String TEMPLATE_RUST = "templateRust";
    private static final String TEMPLATE_JAVASCRIPT = "templateJavascript";
    private static final String SOLUTION_CPP = "solutionCpp";
    private static final String SOLUTION_JAVA = "solutionJava";
    private static final String SOLUTION_PYTHON = "solutionPython";
    private static final String SOLUTION_RUST = "solutionRust";
    private static final String SOLUTION_JAVASCRIPT = "solutionJavascript";
    private static final String TEST_CASES = "testCases";

    private static final Map<String, String> COLUMN_NAMES = Map.ofEntries(
        Map.entry(TITLE, "标题"),
        Map.entry(DIFFICULTY, "难度"),
        Map.entry(SKILL_CATEGORY, "主类别"),
        Map.entry(TAGS, "知识点标签"),
        Map.entry(DESCRIPTION, "题目描述"),
        Map.entry(INPUT_DESC, "输入说明"),
        Map.entry(OUTPUT_DESC, "输出说明"),
        Map.entry(SAMPLE_INPUT, "样例输入"),
        Map.entry(SAMPLE_OUTPUT, "样例输出"),
        Map.entry(TIME_COMPLEXITY, "时间复杂度"),
        Map.entry(SPACE_COMPLEXITY, "空间复杂度"),
        Map.entry(TIME_LIMIT, "时间限制(ms)"),
        Map.entry(MEMORY_LIMIT, "内存限制(MB)"),
        Map.entry(REFERENCE_ANSWER, "参考答案说明"),
        Map.entry(HINTS, "解题提示"),
        Map.entry(TEMPLATE_CPP, "C++代码模板"),
        Map.entry(TEMPLATE_JAVA, "Java代码模板"),
        Map.entry(TEMPLATE_PYTHON, "Python代码模板"),
        Map.entry(TEMPLATE_RUST, "Rust代码模板"),
        Map.entry(TEMPLATE_JAVASCRIPT, "JavaScript代码模板"),
        Map.entry(SOLUTION_CPP, "C++参考解"),
        Map.entry(SOLUTION_JAVA, "Java参考解"),
        Map.entry(SOLUTION_PYTHON, "Python参考解"),
        Map.entry(SOLUTION_RUST, "Rust参考解"),
        Map.entry(SOLUTION_JAVASCRIPT, "JavaScript参考解"),
        Map.entry(TEST_CASES, "测试点")
    );

    private static final List<String> REQUIRED_BATCH_COLUMNS = List.of(
        TITLE, DIFFICULTY, SKILL_CATEGORY, REFERENCE_ANSWER,
        TEMPLATE_CPP, TEMPLATE_JAVA, TEMPLATE_PYTHON, TEMPLATE_RUST, TEMPLATE_JAVASCRIPT,
        SOLUTION_CPP, SOLUTION_JAVA, SOLUTION_PYTHON, SOLUTION_RUST, SOLUTION_JAVASCRIPT, TEST_CASES);

    private final ProblemService problemService;
    private final KnowledgeTagMapper tagMapper;
    private final Validator validator;

    public ProblemExcelImportService(ProblemService problemService, KnowledgeTagMapper tagMapper,
                                     Validator validator) {
        this.problemService = problemService;
        this.tagMapper = tagMapper;
        this.validator = validator;
    }

    @Transactional
    public ProblemImportResultVO importProblems(MultipartFile file) {
        return importProblemsInternal(file);
    }

    /** 异步 Worker 使用的入口：文件已经从持久化对象存储读入内存。 */
    @Transactional
    public ProblemImportResultVO importProblems(String filename, byte[] content) {
        return importProblemsInternal(new ByteMultipartFile(filename, content));
    }

    private ProblemImportResultVO importProblemsInternal(MultipartFile file) {
        validateFile(file);
        List<SourceRow> sourceRows = readSourceRows(file);
        if (sourceRows.isEmpty()) {
            throw new BizException("Excel 中没有可导入的题目数据");
        }

        Map<String, Long> tagIdsByName = new LinkedHashMap<>(tagMapper.selectListByQuery(
                QueryWrapper.create().orderBy(KnowledgeTag::getId, true))
            .stream()
            .collect(Collectors.toMap(tag -> tag.getName().strip(), KnowledgeTag::getId, (left, right) -> left)));

        List<PreparedProblem> prepared = sourceRows.stream()
            .map(row -> parseProblem(row, tagIdsByName))
            .toList();
        markDuplicateTitles(prepared);
        throwIfInvalid(prepared);

        List<ProblemImportResultVO.ImportedProblem> created = new ArrayList<>();
        for (PreparedProblem problem : prepared) {
            Long id = problemService.create(problem.request());
            problemService.addTestCases(id, problem.testCases());
            created.add(new ProblemImportResultVO.ImportedProblem(id, problem.title()));
        }
        return new ProblemImportResultVO(created.size(), created);
    }

    private static final class ByteMultipartFile implements MultipartFile {
        private final String filename;
        private final byte[] content;

        private ByteMultipartFile(String filename, byte[] content) {
            this.filename = filename;
            this.content = content == null ? new byte[0] : content;
        }

        @Override public String getName() { return "file"; }
        @Override public String getOriginalFilename() { return filename; }
        @Override public String getContentType() {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        @Override public boolean isEmpty() { return content.length == 0; }
        @Override public long getSize() { return content.length; }
        @Override public byte[] getBytes() { return content.clone(); }
        @Override public InputStream getInputStream() { return new java.io.ByteArrayInputStream(content); }
        @Override public void transferTo(java.io.File dest) throws IOException {
            java.nio.file.Files.write(dest.toPath(), content);
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要导入的 Excel 文件");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BizException("请上传 .xlsx 格式的 Excel 文件");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BizException("导入文件不能超过 20MB");
        }
    }

    private List<SourceRow> readSourceRows(MultipartFile file) {
        Workbook workbook;
        try (InputStream input = file.getInputStream()) {
            workbook = WorkbookFactory.create(input);
        } catch (EncryptedDocumentException e) {
            throw new BizException("Excel 文件已加密，无法导入");
        } catch (IOException | RuntimeException e) {
            throw new BizException("Excel 文件无法读取，请使用后台下载的模板重新填写");
        }
        if (!(workbook instanceof XSSFWorkbook)) {
            closeQuietly(workbook);
            throw new BizException("只支持 .xlsx 格式的 Excel 文件");
        }

        try (workbook) {
            List<SourceRow> batchRows = readBatchRows(workbook.getSheet("批量填写"));
            List<SourceRow> formRows = readFormRows(workbook.getSheet("填写模板"));
            if (!batchRows.isEmpty() && !formRows.isEmpty()) {
                throw new BizException("“批量填写”和“填写模板”同时有数据，请只填写一个工作表");
            }
            if (batchRows.size() > MAX_PROBLEMS || formRows.size() > MAX_PROBLEMS) {
                throw new BizException("一次最多导入 " + MAX_PROBLEMS + " 道题目");
            }
            return !batchRows.isEmpty() ? batchRows : formRows;
        } catch (IOException e) {
            throw new BizException("Excel 文件读取失败，请重新上传");
        }
    }

    private List<SourceRow> readBatchRows(Sheet sheet) {
        if (sheet == null) {
            return List.of();
        }
        int headerRowIndex = -1;
        Map<String, Integer> columns = Map.of();
        int scanEnd = Math.min(sheet.getLastRowNum(), 20);
        for (int rowIndex = 0; rowIndex <= scanEnd; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Map<String, Integer> candidate = mapColumns(row);
            if (candidate.size() > columns.size()) {
                columns = candidate;
                headerRowIndex = rowIndex;
            }
        }
        if (columns.size() < 3) {
            if (hasAnyText(sheet)) {
                throw new BizException("未找到“批量填写”表头，请使用后台下载的模板");
            }
            return List.of();
        }

        List<SourceRow> rows = new ArrayList<>();
        for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            boolean hasData = false;
            for (Map.Entry<String, Integer> column : columns.entrySet()) {
                String value = cellText(row, column.getValue());
                values.put(column.getKey(), value);
                if (StringUtils.hasText(value)) {
                    hasData = true;
                }
            }
            if (hasData) {
                rows.add(new SourceRow("第" + (rowIndex + 1) + "行", Map.copyOf(values)));
            }
        }
        Map<String, Integer> headerColumns = columns;
        if (!rows.isEmpty()) {
            List<String> missing = REQUIRED_BATCH_COLUMNS.stream()
                .filter(column -> !headerColumns.containsKey(column))
                .map(COLUMN_NAMES::get)
                .toList();
            if (!missing.isEmpty()) {
                throw new BizException("“批量填写”缺少列：" + String.join("、", missing));
            }
        }
        return rows;
    }

    private List<SourceRow> readFormRows(Sheet sheet) {
        if (sheet == null) {
            return List.of();
        }
        Map<String, String> values = new LinkedHashMap<>();
        int matchedFields = 0;
        boolean hasValue = false;
        for (int rowIndex = 0; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            String column = columnKey(cellText(row, 0));
            if (column == null) {
                continue;
            }
            matchedFields++;
            String value = cellText(row, 1);
            values.put(column, value);
            if (StringUtils.hasText(value)) {
                hasValue = true;
            }
        }
        if (matchedFields == 0 || !hasValue) {
            return List.of();
        }
        return List.of(new SourceRow("填写模板", Map.copyOf(values)));
    }

    private Map<String, Integer> mapColumns(Row row) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (Cell cell : row) {
            String key = columnKey(cellText(cell));
            if (key != null) {
                columns.putIfAbsent(key, cell.getColumnIndex());
            }
        }
        return columns;
    }

    private static String columnKey(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < raw.length(); index++) {
            char ch = raw.charAt(index);
            if (Character.isWhitespace(ch) || ch == '\u3000' || ch == '\uFEFF' || ch == '*') {
                continue;
            }
            builder.append(Character.toLowerCase(ch));
        }
        String normalized = builder.toString();
        if (normalized.startsWith("标题")) return TITLE;
        if (normalized.startsWith("难度")) return DIFFICULTY;
        if (normalized.startsWith("主类别")) return SKILL_CATEGORY;
        if (normalized.startsWith("知识点标签")) return TAGS;
        if (normalized.startsWith("题目描述")) return DESCRIPTION;
        if (normalized.startsWith("输入说明")) return INPUT_DESC;
        if (normalized.startsWith("输出说明")) return OUTPUT_DESC;
        if (normalized.startsWith("样例输入")) return SAMPLE_INPUT;
        if (normalized.startsWith("样例输出")) return SAMPLE_OUTPUT;
        if (normalized.startsWith("时间复杂度")) return TIME_COMPLEXITY;
        if (normalized.startsWith("空间复杂度")) return SPACE_COMPLEXITY;
        if (normalized.startsWith("时间限制")) return TIME_LIMIT;
        if (normalized.startsWith("内存限制")) return MEMORY_LIMIT;
        if (normalized.startsWith("参考答案说明") || normalized.startsWith("参考答案")) return REFERENCE_ANSWER;
        if (normalized.startsWith("渐进提示") || normalized.startsWith("解题提示")) return HINTS;
        if (normalized.startsWith("c++代码模板")) return TEMPLATE_CPP;
        if (normalized.startsWith("java代码模板")) return TEMPLATE_JAVA;
        if (normalized.startsWith("python代码模板")) return TEMPLATE_PYTHON;
        if (normalized.startsWith("rust代码模板")) return TEMPLATE_RUST;
        if (normalized.startsWith("javascript代码模板")) return TEMPLATE_JAVASCRIPT;
        if (normalized.startsWith("c++参考解")) return SOLUTION_CPP;
        if (normalized.startsWith("java参考解")) return SOLUTION_JAVA;
        if (normalized.startsWith("python参考解")) return SOLUTION_PYTHON;
        if (normalized.startsWith("rust参考解")) return SOLUTION_RUST;
        if (normalized.startsWith("javascript参考解")) return SOLUTION_JAVASCRIPT;
        if (normalized.startsWith("测试点")) return TEST_CASES;
        return null;
    }

    private PreparedProblem parseProblem(SourceRow row, Map<String, Long> tagIdsByName) {
        Map<String, String> values = row.values();
        List<String> errors = new ArrayList<>();
        String title = clean(values.get(TITLE));
        Integer difficulty = parseDifficulty(values.get(DIFFICULTY), errors);
        String skillCategory = parseSkillCategory(values.get(SKILL_CATEGORY), errors);
        List<Long> tagIds = parseTags(values.get(TAGS), tagIdsByName, errors);
        Integer timeLimit = parseIntegerOrDefault(values.get(TIME_LIMIT), 1000, "时间限制（ms）", errors);
        Integer memoryLimit = parseIntegerOrDefault(values.get(MEMORY_LIMIT), 256, "内存限制（MB）", errors);
        String referenceAnswer = clean(values.get(REFERENCE_ANSWER));
        List<String> hints = parseHints(values.get(HINTS));
        List<TestCaseRequest> testCases = parseTestCases(values.get(TEST_CASES), errors);

        List<TemplateItem> templates = List.of(
            new TemplateItem("cpp", requiredCode(values.get(TEMPLATE_CPP), "C++代码模板", errors)),
            new TemplateItem("java", requiredCode(values.get(TEMPLATE_JAVA), "Java代码模板", errors)),
            new TemplateItem("python", requiredCode(values.get(TEMPLATE_PYTHON), "Python代码模板", errors)),
            new TemplateItem("rust", requiredCode(values.get(TEMPLATE_RUST), "Rust代码模板", errors)),
            new TemplateItem("javascript", requiredCode(values.get(TEMPLATE_JAVASCRIPT), "JavaScript代码模板", errors))
        );
        Map<String, String> referenceSolutions = new LinkedHashMap<>();
        for (String language : LANGUAGES) {
            referenceSolutions.put(language, requiredCode(
                values.get(solutionColumn(language)), LANGUAGE_NAMES.get(language) + "参考解", errors));
        }

        ProblemSaveRequest request = new ProblemSaveRequest(
            title == null ? "" : title,
            difficulty,
            "PROGRAMMING",
            skillCategory,
            clean(values.get(DESCRIPTION)),
            clean(values.get(INPUT_DESC)),
            clean(values.get(OUTPUT_DESC)),
            clean(values.get(SAMPLE_INPUT)),
            clean(values.get(SAMPLE_OUTPUT)),
            clean(values.get(TIME_COMPLEXITY)),
            clean(values.get(SPACE_COMPLEXITY)),
            tagIds,
            templates,
            timeLimit,
            memoryLimit,
            referenceAnswer == null ? "" : referenceAnswer,
            referenceSolutions,
            hints
        );
        for (ConstraintViolation<ProblemSaveRequest> violation : validator.validate(request)) {
            addError(errors, violation.getMessage());
        }
        return new PreparedProblem(row.location(), title == null ? "" : title, request, testCases, errors);
    }

    private static String solutionColumn(String language) {
        return switch (language) {
            case "cpp" -> SOLUTION_CPP;
            case "java" -> SOLUTION_JAVA;
            case "python" -> SOLUTION_PYTHON;
            case "rust" -> SOLUTION_RUST;
            default -> SOLUTION_JAVASCRIPT;
        };
    }

    private static Integer parseDifficulty(String raw, List<String> errors) {
        String value = clean(raw);
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "简单", "1", "easy" -> 1;
            case "中等", "2", "medium" -> 2;
            case "困难", "3", "hard" -> 3;
            default -> {
                addError(errors, "难度无效，请选择：简单 / 中等 / 困难");
                yield 1;
            }
        };
    }

    private static String parseSkillCategory(String raw, List<String> errors) {
        String value = clean(raw);
        if (value == null) {
            addError(errors, "主类别不能为空");
            return "ALGORITHM";
        }
        String normalized = value.toUpperCase(Locale.ROOT);
        if (Set.of("DATA_STRUCTURE", "ALGORITHM", "DESIGN", "ENGINEERING").contains(normalized)) {
            return normalized;
        }
        return switch (value) {
            case "数据结构" -> "DATA_STRUCTURE";
            case "算法" -> "ALGORITHM";
            case "设计" -> "DESIGN";
            case "基础架构" -> "ENGINEERING";
            default -> {
                addError(errors, "主类别无效，请选择：数据结构 / 算法 / 设计 / 基础架构");
                yield "ALGORITHM";
            }
        };
    }

    private List<Long> parseTags(String raw, Map<String, Long> tagIdsByName, List<String> errors) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (String part : raw.split("[；;、\\r\\n]+")) {
            String name = part.strip();
            if (name.isEmpty()) {
                continue;
            }
            Long id = tagIdsByName.get(name);
            if (id == null) {
                if (name.length() > 50) {
                    addError(errors, "知识点标签最长 50 个字符：" + name);
                    continue;
                }
                try {
                    id = problemService.createTag(new TagSaveRequest(name, null));
                    tagIdsByName.put(name, id);
                } catch (BizException e) {
                    addError(errors, StringUtils.hasText(e.getMessage())
                        ? e.getMessage() : "知识点标签创建失败：" + name);
                    continue;
                }
            }
            ids.add(id);
        }
        return List.copyOf(ids);
    }

    private static Integer parseIntegerOrDefault(String raw, int defaultValue, String fieldName,
                                                 List<String> errors) {
        String value = clean(raw);
        if (value == null) {
            return defaultValue;
        }
        try {
            return new BigDecimal(value).intValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            addError(errors, fieldName + "必须是整数");
            return defaultValue;
        }
    }

    private static String requiredCode(String raw, String fieldName, List<String> errors) {
        String value = clean(raw);
        if (value == null) {
            addError(errors, "缺少" + fieldName);
            return "";
        }
        return value;
    }

    private static List<String> parseHints(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
        List<String> hints = new ArrayList<>();
        for (String line : normalized.split("\n")) {
            String hint = line.strip();
            if (!hint.isEmpty()) {
                hints.add(hint);
            }
        }
        return hints;
    }

    private static List<TestCaseRequest> parseTestCases(String raw, List<String> errors) {
        if (!StringUtils.hasText(raw)) {
            addError(errors, "测试点不能为空，至少填写 1 条");
            return List.of();
        }
        try {
            return ProblemService.parseTestCases(raw);
        } catch (BizException e) {
            addError(errors, e.getMessage());
            return List.of();
        }
    }

    private static void markDuplicateTitles(List<PreparedProblem> problems) {
        Map<String, String> firstLocation = new HashMap<>();
        for (PreparedProblem problem : problems) {
            String title = problem.title().strip().toLowerCase(Locale.ROOT);
            if (title.isEmpty()) {
                continue;
            }
            String existing = firstLocation.putIfAbsent(title, problem.location());
            if (existing != null) {
                addError(problem.errors(), "标题与" + existing + "重复");
            }
        }
    }

    private static void throwIfInvalid(List<PreparedProblem> problems) {
        List<String> messages = new ArrayList<>();
        for (PreparedProblem problem : problems) {
            for (String error : problem.errors()) {
                messages.add(problem.location() + "：" + error);
            }
        }
        if (messages.isEmpty()) {
            return;
        }
        String detail = messages.stream().limit(MAX_ERRORS).collect(Collectors.joining("\n"));
        if (messages.size() > MAX_ERRORS) {
            detail += "\n……另有 " + (messages.size() - MAX_ERRORS) + " 条错误";
        }
        throw new BizException("导入失败，请修正后重新上传：\n" + detail);
    }

    private static boolean hasAnyText(Sheet sheet) {
        for (Row row : sheet) {
            for (Cell cell : row) {
                if (StringUtils.hasText(cellText(cell))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String cellText(Row row, int column) {
        if (row == null || column < 0) {
            return "";
        }
        Cell cell = row.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        return cell == null ? "" : cellText(cell);
    }

    private static String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        return switch (type) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> numericText(cell.getNumericCellValue());
            case BOOLEAN -> Boolean.toString(cell.getBooleanCellValue());
            case BLANK, ERROR, _NONE -> "";
            case FORMULA -> "";
        };
    }

    private static String numericText(double value) {
        if (value == Math.rint(value) && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
            return Long.toString((long) value);
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static String clean(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private static void addError(List<String> errors, String message) {
        if (message != null && !errors.contains(message)) {
            errors.add(message);
        }
    }

    private static void closeQuietly(Workbook workbook) {
        try {
            workbook.close();
        } catch (IOException ignored) {
            // 非 xlsx 文件无需继续处理。
        }
    }

    private record SourceRow(String location, Map<String, String> values) {
    }

    private record PreparedProblem(String location, String title, ProblemSaveRequest request,
                                   List<TestCaseRequest> testCases, List<String> errors) {
    }
}
