package com.javaai.langchain4j.mcp;

import org.junit.jupiter.api.Test;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnnualReportMcpProcessManagerTest {
    @Test void startsAndStopsPythonWithBackendLifecycle() throws Exception {
        Path root = Path.of("services/annual-report-parser").toAbsolutePath();
        Path python = root.resolve(".venv/Scripts/python.exe");
        AnnualReportMcpProcessManager manager = new AnnualReportMcpProcessManager(
                root.toString(), python.toString(), "http://127.0.0.1:18089", 10, true);
        try {
            manager.start();
            assertTrue(manager.isRunning());
            assertTrue(healthy("http://127.0.0.1:18089/health"));
        } finally {
            manager.stop();
        }
        assertFalse(manager.isRunning());
    }

    private boolean healthy(String value) {
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(value).toURL().openConnection();
            connection.setConnectTimeout(300);
            connection.setReadTimeout(300);
            return connection.getResponseCode() == 200;
        } catch (Exception ignored) { return false; }
    }
}
