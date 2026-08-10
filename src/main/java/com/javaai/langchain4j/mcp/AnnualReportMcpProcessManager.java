/** 文件职责：封装外部能力调用、资源管理或请求分发。 */
package com.javaai.langchain4j.mcp;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/** Local all-in-one launcher. Production can disable it and run the MCP service as a sidecar. */
@Component
@ConditionalOnProperty(name = "annual-report.mcp.embedded.enabled", havingValue = "true")
public class AnnualReportMcpProcessManager implements SmartLifecycle {
  private static final Logger log = LoggerFactory.getLogger(AnnualReportMcpProcessManager.class);
  private final Path workingDirectory;
  private final String pythonCommand;
  private final URI healthUri;
  private final Duration startupTimeout;
  private final boolean required;
  private volatile Process process;
  private volatile boolean running;

  public AnnualReportMcpProcessManager(
      @Value("${annual-report.mcp.embedded.working-directory:services/annual-report-parser}")
          String workingDirectory,
      @Value(
              "${annual-report.mcp.embedded.python-command:services/annual-report-parser/.venv/Scripts/python.exe}")
          String pythonCommand,
      @Value("${mcp.server.base-url:http://localhost:8088}") String baseUrl,
      @Value("${annual-report.mcp.embedded.startup-timeout-seconds:20}") long startupTimeoutSeconds,
      @Value("${annual-report.mcp.embedded.required:true}") boolean required) {
    this.workingDirectory = Path.of(workingDirectory).toAbsolutePath().normalize();
    Path configured = Path.of(pythonCommand);
    this.pythonCommand =
        configured.isAbsolute()
            ? configured.normalize().toString()
            : Path.of("").toAbsolutePath().resolve(configured).normalize().toString();
    this.healthUri = URI.create(baseUrl.endsWith("/") ? baseUrl + "health" : baseUrl + "/health");
    this.startupTimeout = Duration.ofSeconds(Math.max(3, Math.min(startupTimeoutSeconds, 120)));
    this.required = required;
  }

  @Override
  public synchronized void start() {
    if (running) return;
    if (healthy()) {
      running = true;
      log.info("Annual-report MCP is already available at {}", healthUri);
      return;
    }
    try {
      if (!Files.isDirectory(workingDirectory))
        throw new IllegalStateException(
            "MCP working directory does not exist: " + workingDirectory);
      if (!Files.isRegularFile(Path.of(pythonCommand)))
        throw new IllegalStateException(
            "MCP Python runtime does not exist: "
                + pythonCommand
                + "; run services/annual-report-parser/bootstrap.ps1 first");
      process =
          new ProcessBuilder(
                  pythonCommand,
                  "-m",
                  "annual_report_parser.server",
                  "--host",
                  "127.0.0.1",
                  "--port",
                  String.valueOf(healthUri.getPort()))
              .directory(workingDirectory.toFile())
              .redirectError(ProcessBuilder.Redirect.INHERIT)
              .redirectOutput(ProcessBuilder.Redirect.INHERIT)
              .start();
      long deadline = System.nanoTime() + startupTimeout.toNanos();
      while (System.nanoTime() < deadline && process.isAlive()) {
        if (healthy()) {
          running = true;
          log.info(
              "Annual-report MCP started with Java backend: pid={}, health={}",
              process.pid(),
              healthUri);
          return;
        }
        TimeUnit.MILLISECONDS.sleep(200);
      }
      throw new IllegalStateException(
          "MCP did not become healthy within " + startupTimeout.toSeconds() + " seconds");
    } catch (Exception error) {
      stopOwnedProcess();
      if (required)
        throw new IllegalStateException("Cannot start embedded annual-report MCP", error);
      log.warn(
          "Embedded annual-report MCP is unavailable; upload pipeline will use fallback: {}",
          error.getMessage());
    }
  }

  private boolean healthy() {
    try {
      HttpURLConnection connection = (HttpURLConnection) healthUri.toURL().openConnection();
      connection.setConnectTimeout(500);
      connection.setReadTimeout(1000);
      connection.setRequestMethod("GET");
      return connection.getResponseCode() == 200;
    } catch (Exception ignored) {
      return false;
    }
  }

  @Override
  public synchronized void stop() {
    stopOwnedProcess();
    running = false;
  }

  private void stopOwnedProcess() {
    Process owned = process;
    process = null;
    if (owned == null || !owned.isAlive()) return;
    owned.destroy();
    try {
      if (!owned.waitFor(3, TimeUnit.SECONDS)) owned.destroyForcibly();
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      owned.destroyForcibly();
    }
  }

  @Override
  public boolean isRunning() {
    return running && (process == null || process.isAlive());
  }

  @Override
  public int getPhase() {
    return Integer.MIN_VALUE + 100;
  }
}
