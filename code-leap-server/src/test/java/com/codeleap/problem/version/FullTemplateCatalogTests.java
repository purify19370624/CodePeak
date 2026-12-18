package com.codeleap.problem.version;

import static org.junit.jupiter.api.Assertions.assertTrue;

import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

class FullTemplateCatalogTests {

    private final FullTemplateCatalog catalog = new FullTemplateCatalog(new ObjectMapper());

    @Test
    void providesBackendOnlyEntrypointsForAllLanguages() {
        assertTrue(catalog.completeTemplate(12L, "cpp").contains("int main()"));
        assertTrue(catalog.completeTemplate(12L, "java").contains("public static void main"));
        assertTrue(catalog.completeTemplate(12L, "python").contains("Solution().add"));
        assertTrue(catalog.completeTemplate(12L, "rust").contains("fn main()"));
        assertTrue(catalog.completeTemplate(12L, "javascript").contains("readFileSync(0"));
    }

    @Test
    void allLanguagesUseTheDocumentedCycleOutput() {
        for (String language : new String[] { "cpp", "java", "python", "rust", "javascript" }) {
            String template = catalog.completeTemplate(109L, language);
            assertTrue(template.contains("HAS CYCLE"), language);
        }
    }
}
