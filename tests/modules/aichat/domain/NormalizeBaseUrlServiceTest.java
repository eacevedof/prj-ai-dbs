package modules.aichat.domain;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.aichat.domain.services.NormalizeBaseUrlService;

/**
 * La URL base de la IA: el host que se enseña en el consentimiento y el aviso de http:// (la key viaja sin cifrar).
 */
final class NormalizeBaseUrlServiceTest extends AbstractTestCase {

    private final NormalizeBaseUrlService normalizeBaseUrlService = NormalizeBaseUrlService.getInstance();

    @Test
    void testHostIsTheServerTheDataIsSentTo() {
        assertEquals("api.openai.com", normalizeBaseUrlService.getHost("https://api.openai.com/v1/"));
        assertEquals("localhost", normalizeBaseUrlService.getHost(" http://localhost:11434/v1 "));
        assertEquals("not a url", normalizeBaseUrlService.getHost("not a url"));
    }

    @Test
    void testOnlyHttpIsInsecure() {
        assertTrue(normalizeBaseUrlService.isInsecure("http://localhost:11434/v1"));
        assertTrue(normalizeBaseUrlService.isInsecure("HTTP://example.com"));
        assertFalse(normalizeBaseUrlService.isInsecure("https://api.openai.com/v1"));
        assertFalse(normalizeBaseUrlService.isInsecure(""));
    }
}
