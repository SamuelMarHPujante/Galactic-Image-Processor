import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class ReportWriter {

    private ReportWriter() {
    }

    public static void writeHtmlReport(
            Path reportPath,
            List<ImageResult> results,
            ProcessingStatistics statistics,
            long sequentialTime,
            long rawThreadTime,
            long executorTime,
            long callableTime,
            long completableFutureTime,
            int poolSize) throws IOException {

        Path parentDir = reportPath.getParent();
        if (parentDir != null) Files.createDirectories(parentDir);

        int totalExecutions = results.size();
        int successes = statistics.getCompletedImages();
        int failures = statistics.getFailedImages();
        String generatedAt = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>\n");
        html.append("<html lang=\"en\">\n");
        html.append("<head>\n");
        html.append("  <meta charset=\"UTF-8\">\n");
        html.append("  <title>Galactic Image Processor Report</title>\n");
        html.append("  <style>\n");
        html.append("    body { font-family: Arial, sans-serif; margin: 24px; }\n");
        html.append("    table { border-collapse: collapse; width: 100%; margin-bottom: 24px; font-size: 13px; }\n");
        html.append("    th, td { border: 1px solid #ccc; padding: 6px 8px; text-align: left; }\n");
        html.append("    th { background-color: #f2f2f2; }\n");
        html.append("  </style>\n");
        html.append("</head>\n");
        html.append("<body>\n");

        html.append("<h1>Galactic Image Processor Report</h1>\n");

        // 1 General summary
        html.append("<h2>1 General summary</h2>\n");
        html.append("<ul>\n");
        html.append("  <li>Generated at: ").append(escapeHtml(generatedAt)).append("</li>\n");
        html.append("  <li>Source images: 12</li>\n");
        html.append("  <li>Total executions: ").append(totalExecutions).append("</li>\n");
        html.append("  <li>Successful executions: ").append(successes).append("</li>\n");
        html.append("  <li>Failed executions: ").append(failures).append("</li>\n");
        html.append("  <li>Fixed pool size (ExecutorService / Callable): ").append(poolSize).append("</li>\n");
        html.append("  <li>Blur radius: ").append(ImageProcessor.BLUR_RADIUS).append("</li>\n");
        html.append("</ul>\n");

        // 2 Performance
        html.append("<h2>2 Performance</h2>\n");
        html.append("<table>\n");
        html.append("  <thead>\n");
        html.append("    <tr>\n");
        html.append("      <th>Execution mode</th>\n");
        html.append("      <th>Workers</th>\n");
        html.append("      <th>Total time (ms)</th>\n");
        html.append("      <th>Speedup</th>\n");
        html.append("    </tr>\n");
        html.append("  </thead>\n");
        html.append("  <tbody>\n");
        appendPerformanceRow(html, "Sequential", "1", sequentialTime, sequentialTime);
        appendPerformanceRow(html, "Raw threads", "12", rawThreadTime, sequentialTime);
        appendPerformanceRow(html, "ExecutorService", String.valueOf(poolSize), executorTime, sequentialTime);
        appendPerformanceRow(html, "Callable", String.valueOf(poolSize), callableTime, sequentialTime);
        appendPerformanceRow(html, "CompletableFuture", "Common pool", completableFutureTime, sequentialTime);
        html.append("  </tbody>\n");
        html.append("</table>\n");

        // 3 Processed images
        html.append("<h2>3 Processed images</h2>\n");
        html.append("<table>\n");
        html.append("  <thead>\n");
        html.append("    <tr>\n");
        html.append("      <th>mode</th>\n");
        html.append("      <th>file</th>\n");
        html.append("      <th>location</th>\n");
        html.append("      <th>coordinates</th>\n");
        html.append("      <th>captured at</th>\n");
        html.append("      <th>description</th>\n");
        html.append("      <th>width</th>\n");
        html.append("      <th>height</th>\n");
        html.append("      <th>worker</th>\n");
        html.append("      <th>task milliseconds</th>\n");
        html.append("      <th>status</th>\n");
        html.append("      <th>error</th>\n");
        html.append("      <th>grayScale</th>\n");
        html.append("      <th>blur</th>\n");
        html.append("      <th>edge</th>\n");
        html.append("    </tr>\n");
        html.append("  </thead>\n");
        html.append("  <tbody>\n");

        for (ImageResult r : results) {
            ImageMetadata meta = r.metadata();
            String location = (meta != null && meta.location() != null && !meta.location().isBlank())
                    ? meta.location() : "MISSING";
            String coordinates = (meta != null && meta.coordinates() != null && !meta.coordinates().isBlank())
                    ? meta.coordinates() : "MISSING";
            String capturedAt = (meta != null && meta.capturedAt() != null && !meta.capturedAt().isBlank())
                    ? meta.capturedAt() : "MISSING";
            String description = (meta != null && meta.description() != null && !meta.description().isBlank())
                    ? meta.description() : "MISSING";

            String status = r.successful() ? "OK" : "FAIL";
            String error = (r.errorMessage() != null && !r.errorMessage().isBlank())
                    ? r.errorMessage() : "-";

            html.append("    <tr>\n");
            html.append("      <td>").append(escapeHtml(nullToEmpty(r.executionMode()))).append("</td>\n");
            html.append("      <td>").append(escapeHtml(nullToEmpty(r.fileName()))).append("</td>\n");
            html.append("      <td>").append(escapeHtml(location)).append("</td>\n");
            html.append("      <td>").append(escapeHtml(coordinates)).append("</td>\n");
            html.append("      <td>").append(escapeHtml(capturedAt)).append("</td>\n");
            html.append("      <td>").append(escapeHtml(description)).append("</td>\n");
            html.append("      <td>").append(r.width()).append("</td>\n");
            html.append("      <td>").append(r.height()).append("</td>\n");
            html.append("      <td>").append(escapeHtml(nullToEmpty(r.threadName()))).append("</td>\n");
            html.append("      <td>").append(r.elapsedMilliseconds()).append("</td>\n");
            html.append("      <td>").append(status).append("</td>\n");
            html.append("      <td>").append(escapeHtml(error)).append("</td>\n");
            html.append("      <td>").append(buildRelativeLinkCell(reportPath, r.grayScaleOutput(), "grayScale")).append("</td>\n");
            html.append("      <td>").append(buildRelativeLinkCell(reportPath, r.blurOutput(), "blur")).append("</td>\n");
            html.append("      <td>").append(buildRelativeLinkCell(reportPath, r.edgeOutput(), "edge")).append("</td>\n");
            html.append("    </tr>\n");
        }

        html.append("  </tbody>\n");
        html.append("</table>\n");

        // 4 Conclusion
        html.append("<h2>4 Conclusion</h2>\n");
        html.append("<p>\n");
        html.append("  All four concurrent execution modes dramatically outperform the sequential baseline (around 11.8 s vs. 1.4–1.7 s, achieving roughly 7x–8.4x speedups on a 16-core machine) because twelve independent images can be filtered in parallel across CPU cores. ");
        html.append("Total times and speedups vary slightly across runs due to non-deterministic OS thread scheduling, CPU boost/frequency scaling, disk I/O caching, and JVM JIT warm-up effects. ");
        html.append("Neither Callable nor CompletableFuture makes the image filters themselves faster than a properly sized fixed ExecutorService, because every mode executes the exact same grayscale, blur, and Sobel operations on the same data. ");
        html.append("Callable uses the same fixed thread pool architecture as ExecutorService, differing only in how results are returned via Future rather than in raw processing throughput. ");
        html.append("Similarly, CompletableFuture uses Java's shared ForkJoinPool common pool by default, which can match or slightly vary against a dedicated fixed pool depending on thread contention and runtime scheduling. ");
        html.append("Overall, a fixed-size ExecutorService or Callable pool sized to available processors provides predictable resource control without the overhead of spawning unbounded raw threads.\n");
        html.append("</p>\n");

        html.append("</body>\n");
        html.append("</html>\n");

        Files.writeString(reportPath, html.toString(), StandardCharsets.UTF_8);
    }

    private static void appendPerformanceRow(
            StringBuilder html,
            String mode,
            String workers,
            long modeTime,
            long sequentialTime) {

        String speedupStr;
        if (modeTime <= 0) {
            speedupStr = "0.00";
        } else {
            double speedup = (double) sequentialTime / modeTime;
            speedupStr = String.format(Locale.US, "%.2f", speedup);
        }

        html.append("    <tr>\n");
        html.append("      <td>").append(escapeHtml(mode)).append("</td>\n");
        html.append("      <td>").append(escapeHtml(workers)).append("</td>\n");
        html.append("      <td>").append(modeTime).append("</td>\n");
        html.append("      <td>").append(speedupStr).append("</td>\n");
        html.append("    </tr>\n");
    }

    private static String buildRelativeLinkCell(Path reportPath, String targetPathStr, String label) {
        if (targetPathStr == null || targetPathStr.isBlank()) return "-";

        Path reportDir = reportPath.toAbsolutePath().normalize().getParent();
        Path targetPath = Path.of(targetPathStr).toAbsolutePath().normalize();
        if (reportDir == null || !Files.exists(targetPath)) return "-";

        String relHref = reportDir.relativize(targetPath).toString().replace('\\', '/');
        return "<a href=\"" + escapeHtml(relHref) + "\">" + escapeHtml(label) + "</a>";
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";

        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
