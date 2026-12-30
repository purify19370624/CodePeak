package com.codeleap;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 管理员下载模板、上传 Excel 批量创建题目的端到端测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProblemExcelImportFlowTests {

    private static final String XLSX_MEDIA_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    SysUserMapper userMapper;

    @Test
    void adminDownloadsTemplateAndImportsTwoProblems() throws Exception {
        String admin = adminLogin("problem-import-admin-1");
        long tagA = createTag(admin, "批量导入标签A1", "导入测试标签 A");
        long tagB = createTag(admin, "批量导入标签B1", "导入测试标签 B");

        byte[] templateBytes = downloadTemplate(admin);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            assertNotNull(workbook.getSheet("填写模板"));
            Sheet batch = workbook.getSheet("批量填写");
            assertNotNull(batch);
            Sheet tagSheet = workbook.getSheet("标签选项");
            assertNotNull(tagSheet);
            assertTrue(workbook.isSheetHidden(workbook.getSheetIndex(tagSheet)));
            List<String> availableTags = new java.util.ArrayList<>();
            for (Row row : tagSheet) {
                if (row.getCell(0) != null) {
                    availableTags.add(row.getCell(0).getStringCellValue());
                }
            }
            assertTrue(availableTags.containsAll(List.of("批量导入标签A1", "批量导入标签B1")));
            assertTrue(batch.getDataValidations().stream()
                .anyMatch(validation -> "知识点标签".equals(validation.getPromptBoxTitle())));
            assertTrue(workbook.getSheet("填写模板").getDataValidations().stream()
                .anyMatch(validation -> "知识点标签".equals(validation.getPromptBoxTitle())));
            assertEquals("知识点标签（可下拉或手填，多个用；分隔）", batch.getRow(2).getCell(3).getStringCellValue());
            assertEquals("解题提示（每行一条，最多5条，可随时查看）", batch.getRow(2).getCell(14).getStringCellValue());
            for (Cell cell : batch.getRow(2)) {
                assertTrue(!new DataFormatter().formatCellValue(cell).startsWith("题型"),
                    "下载模板不应再包含题型列");
            }
            Sheet form = workbook.getSheet("填写模板");
            assertTrue(form.getRow(7).getCell(2).getStringCellValue().contains("会自动创建"));
            assertEquals("解题提示", form.getRow(18).getCell(0).getStringCellValue());
            assertTrue(form.getRow(18).getCell(2).getStringCellValue().contains("可随时查看"));
            DataFormatter formatter = new DataFormatter();
            for (int rowIndex = 3; rowIndex <= batch.getLastRowNum(); rowIndex++) {
                Row emptyRow = batch.getRow(rowIndex);
                if (emptyRow != null) {
                    for (Cell cell : emptyRow) {
                        assertTrue(formatter.formatCellValue(cell).isBlank(), "下载的模板不应包含示例题目数据");
                    }
                }
            }

            Map<String, String> first = problemFields("批量导入测试：两数之和", "中等", "编程题", "算法");
            first.put("知识点标签", "批量导入标签A1；批量导入标签B1");
            first.put("时间限制", "1500");
            first.put("内存限制", "128");
            first.put("解题提示", "先读入两个整数\n再计算两个整数的和");
            first.put("测试点", "1 2\n---\n3\n===\n4 5\n---\n9");
            writeBatchProblem(batch, 3, first);

            Map<String, String> second = problemFields("批量导入测试：最大值", "简单", "PROGRAMMING", "数据结构");
            second.put("知识点标签", "批量导入标签A1");
            second.put("测试点", "3\n9 2 7\n---\n9");
            writeBatchProblem(batch, 4, second);

            JsonNode result = uploadWorkbook(admin, workbook, "两道题批量导入.xlsx");
            assertEquals(2, result.path("importedCount").asInt());
            JsonNode imported = result.path("problems");
            long firstId = imported.path(0).path("id").asLong();
            long secondId = imported.path(1).path("id").asLong();
            assertEquals("批量导入测试：两数之和", imported.path(0).path("title").asText());
            assertEquals("批量导入测试：最大值", imported.path(1).path("title").asText());

            Map<String, Object> firstRow = jdbc.queryForMap("SELECT * FROM problem WHERE id = ?", firstId);
            assertEquals("批量导入测试：两数之和", firstRow.get("title"));
            assertEquals(2, ((Number) firstRow.get("difficulty")).intValue());
            assertEquals("PROGRAMMING", firstRow.get("problem_type"));
            assertEquals("ALGORITHM", firstRow.get("skill_category"));
            assertEquals(1500, ((Number) firstRow.get("time_limit_ms")).intValue());
            assertEquals(128, ((Number) firstRow.get("memory_limit_mb")).intValue());
            assertNull(firstRow.get("published_version_id"));
            assertEquals(2, count("SELECT COUNT(*) FROM problem_tag WHERE problem_id = ?", firstId));
            assertTrue(jdbc.queryForList(
                "SELECT tag_id FROM problem_tag WHERE problem_id = ? ORDER BY tag_id", Long.class, firstId)
                .containsAll(List.of(tagA, tagB)));
            assertEquals(5, count("SELECT COUNT(*) FROM problem_template WHERE problem_id = ?", firstId));
            assertEquals(5, count("SELECT COUNT(*) FROM problem_reference_solution WHERE problem_id = ?", firstId));
            assertEquals(2, count("SELECT COUNT(*) FROM problem_hint WHERE problem_id = ?", firstId));
            assertEquals(2, count("SELECT COUNT(*) FROM problem_test_case WHERE problem_id = ?", firstId));
            assertEquals("参考思路：使用加法。", jdbc.queryForObject(
                "SELECT reference_answer FROM problem_answer WHERE problem_id = ?", String.class, firstId));

            Map<String, Object> secondRow = jdbc.queryForMap("SELECT * FROM problem WHERE id = ?", secondId);
            assertEquals(1, ((Number) secondRow.get("difficulty")).intValue());
            assertEquals("DATA_STRUCTURE", secondRow.get("skill_category"));
            assertEquals(1000, ((Number) secondRow.get("time_limit_ms")).intValue());
            assertEquals(256, ((Number) secondRow.get("memory_limit_mb")).intValue());
            assertEquals(1, count("SELECT COUNT(*) FROM problem_tag WHERE problem_id = ?", secondId));
            assertEquals(1, count("SELECT COUNT(*) FROM problem_test_case WHERE problem_id = ?", secondId));
        }
    }

    @Test
    void adminImportsSingleProblemFromFormSheet() throws Exception {
        String admin = adminLogin("problem-import-admin-2");

        try (XSSFWorkbook workbook = new XSSFWorkbook(
            new ByteArrayInputStream(downloadTemplate(admin)))) {
            Sheet form = workbook.getSheet("填写模板");
            Map<String, String> fields = problemFields("批量导入表单测试：求和", "困难", "编程题", "基础架构");
            fields.put("知识点标签", "自动创建标签A2；自动创建标签B2");
            fields.put("测试点", "7 8\n---\n15");
            writeFormProblem(form, fields);

            JsonNode result = uploadWorkbook(admin, workbook, "表单填写一道题.xlsx");
            assertEquals(1, result.path("importedCount").asInt());
            long problemId = result.path("problems").path(0).path("id").asLong();
            assertEquals(3, jdbc.queryForObject(
                "SELECT difficulty FROM problem WHERE id = ?", Integer.class, problemId));
            assertEquals("ENGINEERING", jdbc.queryForObject(
                "SELECT skill_category FROM problem WHERE id = ?", String.class, problemId));
            assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM knowledge_tag WHERE name IN ('自动创建标签A2', '自动创建标签B2')",
                Integer.class));
            assertEquals(2, count("SELECT COUNT(*) FROM problem_tag WHERE problem_id = ?", problemId));
        }
    }

    @Test
    void invalidRowRejectsWholeImportAndDoesNotCreateAnything() throws Exception {
        String admin = adminLogin("problem-import-admin-3");
        createTag(admin, "批量导入标签3", null);
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM problem", Integer.class);

        try (XSSFWorkbook workbook = new XSSFWorkbook(
            new ByteArrayInputStream(downloadTemplate(admin)))) {
            Sheet batch = workbook.getSheet("批量填写");
            Map<String, String> valid = problemFields("批量导入有效行3", "简单", "编程题", "算法");
            valid.put("知识点标签", "批量导入标签3");
            writeBatchProblem(batch, 3, valid);

            Map<String, String> invalid = problemFields("批量导入无效行3", "简单", "编程题", "算法");
            invalid.remove("标题");
            writeBatchProblem(batch, 4, invalid);

            MockMultipartFile file = workbookFile(workbook, "包含空标题.xlsx");
            mvc.perform(multipart("/admin/problems/import")
                    .file(file)
                    .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("第5行：标题不能为空")));

            assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM problem", Integer.class));
        }
    }

    @Test
    void importAndTemplateDownloadRequireAdmin() throws Exception {
        mvc.perform(get("/admin/problems/import-template"))
            .andExpect(status().isUnauthorized());
        mvc.perform(multipart("/admin/problems/import"))
            .andExpect(status().isUnauthorized());
    }

    private Map<String, String> problemFields(String title, String difficulty, String type, String category) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("标题", title);
        fields.put("难度", difficulty);
        fields.put("主类别", category);
        fields.put("题目描述", "给定两个整数，计算并输出结果。");
        fields.put("输入说明", "输入两个整数。");
        fields.put("输出说明", "输出计算结果。");
        fields.put("样例输入", "1 2");
        fields.put("样例输出", "3");
        fields.put("时间复杂度", "O(n)");
        fields.put("空间复杂度", "O(1)");
        fields.put("参考答案说明", "参考思路：使用加法。");
        fields.put("C++代码模板", "#include <iostream>\nint main() { return 0; }");
        fields.put("Java代码模板", "public class Main { public static void main(String[] args) {} }");
        fields.put("Python代码模板", "def solve():\n    pass");
        fields.put("Rust代码模板", "fn main() {}");
        fields.put("JavaScript代码模板", "// template");
        fields.put("C++参考解", "#include <iostream>\nint main(){int a,b;std::cin>>a>>b;std::cout<<a+b;}");
        fields.put("Java参考解", "public class Main { public static void main(String[] args) {} }");
        fields.put("Python参考解", "a, b = map(int, input().split())\nprint(a + b)");
        fields.put("Rust参考解", "fn main() {}");
        fields.put("JavaScript参考解", "console.log(0);");
        fields.put("测试点", "1 2\n---\n3");
        return fields;
    }

    private byte[] downloadTemplate(String token) throws Exception {
        MvcResult result = mvc.perform(get("/admin/problems/import-template")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString(XLSX_MEDIA_TYPE)))
            .andExpect(header().string("Content-Disposition", containsString("attachment")))
            .andReturn();
        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertTrue(bytes.length > 1000);
        assertEquals('P', (char) bytes[0]);
        assertEquals('K', (char) bytes[1]);
        return bytes;
    }

    private JsonNode uploadWorkbook(String token, XSSFWorkbook workbook, String filename) throws Exception {
        MockMultipartFile file = workbookFile(workbook, filename);
        String body = mvc.perform(multipart("/admin/problems/import")
                .file(file)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data");
    }

    private MockMultipartFile workbookFile(XSSFWorkbook workbook, String filename) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        workbook.write(output);
        return new MockMultipartFile("file", filename, XLSX_MEDIA_TYPE, output.toByteArray());
    }

    private void writeBatchProblem(Sheet sheet, int rowIndex, Map<String, String> fields) {
        Row row = sheet.createRow(rowIndex);
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            Integer column = findColumn(sheet, entry.getKey());
            assertNotNull(column, "找不到列：" + entry.getKey());
            row.createCell(column).setCellValue(entry.getValue());
        }
    }

    private void writeFormProblem(Sheet sheet, Map<String, String> fields) {
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            Row row = findFormRow(sheet, entry.getKey());
            assertNotNull(row, "找不到表单字段：" + entry.getKey());
            row.createCell(1).setCellValue(entry.getValue());
        }
    }

    private Integer findColumn(Sheet sheet, String prefix) {
        Row header = sheet.getRow(2);
        for (Cell cell : header) {
            if (cell.getStringCellValue().startsWith(prefix)) {
                return cell.getColumnIndex();
            }
        }
        return null;
    }

    private Row findFormRow(Sheet sheet, String prefix) {
        for (int rowIndex = 4; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row != null && row.getCell(0) != null
                && row.getCell(0).getStringCellValue().startsWith(prefix)) {
                return row;
            }
        }
        return null;
    }

    private long createTag(String token, String name, String description) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description);
        String response = mvc.perform(post("/admin/tags")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(body)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").asLong();
    }

    private int count(String sql, long id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }

    private String adminLogin(String username) throws Exception {
        SysUser admin = new SysUser();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setNickname(username);
        admin.setStatus(0);
        admin.setGender(0);
        admin.setDeleted(0);
        userMapper.insertSelective(admin);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) "
            + "SELECT ?, id FROM sys_role WHERE role_code = 'ADMIN'", admin.getId());
        String body = mvc.perform(post("/user/login")
                .contentType(APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"admin123\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("token").asText();
    }
}
