package ru.rvip.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InternalFileUploadBlockFilterTest {

    @Test
    void blocksPostToFiles() {
        assertTrue(InternalFileUploadBlockFilter.isBlocked(HttpMethod.POST, "/api/files"));
        assertTrue(InternalFileUploadBlockFilter.isBlocked(HttpMethod.POST, "/api/files/"));
    }

    @Test
    void keepsGetDeleteAndNestedRoutes() {
        assertFalse(InternalFileUploadBlockFilter.isBlocked(HttpMethod.GET, "/api/files"));
        assertFalse(InternalFileUploadBlockFilter.isBlocked(HttpMethod.GET, "/api/files/a.csv"));
        assertFalse(InternalFileUploadBlockFilter.isBlocked(HttpMethod.DELETE, "/api/files/a.csv"));
        assertFalse(InternalFileUploadBlockFilter.isBlocked(HttpMethod.POST, "/api/reports/contracts/export"));
    }
}
