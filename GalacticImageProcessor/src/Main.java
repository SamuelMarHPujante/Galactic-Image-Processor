import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Main {

    private static final Path INPUT_DIRECTORY = Path.of("input");
    private static final Path OUTPUT_DIRECTORY = Path.of("output");
    private static final List<String> VALID_EXTENSIONS = List.of(".png", ".jpg", ".jpeg");

    /*
     * This is the ONE result list used by the five execution modes.
     * It is synchronized because raw threads and executor workers may add
     * results at the same time. It is cleared once before the complete
     * comparison starts. Each mode adds twelve results, so after every mode
     * finishes it contains the 60 results used by the report.
     */
    private static final List<ImageResult> results = Collections.synchronizedList(new ArrayList<>());

    /*
     * This object summarizes all five execution modes. Its atomic counters are
     * reset once before the complete comparison starts and receive 60 updates.
     */
    private static final ProcessingStatistics statistics = new ProcessingStatistics();

    private static final int POOL_SIZE = Math.max(1, Runtime.getRuntime().availableProcessors());

    public static void main(String[] args) {
        try {
            List<Path> imagePaths = findImages(INPUT_DIRECTORY);
            System.out.println("Images found: " + imagePaths.size());
            resetSharedData();

            long sequentialTime = runSequentially(imagePaths);
            System.out.println("Sequential processing completed in " + sequentialTime + " ms");
            long rawThreadTime = runWithRawThreads(imagePaths);
            System.out.println("Raw threads processing completed in " + rawThreadTime + " ms");
            long executorTime = runWithExecutor(imagePaths);
            System.out.println("Executor processing completed in " + executorTime + " ms");
            long callableTime = runWithCallables(imagePaths);
            System.out.println("Callable processing completed in " + callableTime + " ms");
            long completableFutureTime = runWithCompletableFutures(imagePaths);
            System.out.println("CompletableFuture processing completed in " + completableFutureTime + " ms");

            Path reportPath = OUTPUT_DIRECTORY.resolve(Path.of("report", "report.html"));
            ReportWriter.writeHtmlReport(
                    reportPath,
                    results,
                    statistics,
                    sequentialTime,
                    rawThreadTime,
                    executorTime,
                    callableTime,
                    completableFutureTime,
                    POOL_SIZE
            );

            ImageResult slowestImage = results.stream()
                    .sorted((i1, i2) -> Long.compare(i2.elapsedMilliseconds(), i1.elapsedMilliseconds()))
                    .collect(Collectors.toList())
                    .get(0);

            System.out.println("Slowest image: " + slowestImage.fileName() + " - " +
                    slowestImage.elapsedMilliseconds() + " ms");
        } catch (IOException e) {
            System.err.println("Unable to read the input directory: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Execution was interrupted: " + e.getMessage());
        }
    }

    private static List<Path> findImages(Path directory) throws IOException {
        List<Path> images = new ArrayList<>();
        try (Stream<Path> paths = Files.list(directory)) {
            images = paths
                    .filter(Files::isRegularFile)
                    .filter(i -> {
                        String fileName = i.getFileName().toString().toLowerCase();
                        return VALID_EXTENSIONS.stream().anyMatch(fileName::endsWith);
                    })
                    .filter(path -> {
                        String fileName = path.getFileName().toString();
                        int dotIndex = fileName.lastIndexOf('.');
                        String baseName = (dotIndex == -1) ? fileName : fileName.substring(0, dotIndex);
                        return Files.exists(path.resolveSibling(baseName + ".txt"));
                    })
                    .sorted()
                    .toList();
        }
        return images;
    }

    private static long runSequentially(List<Path> images) {
        long startTime = System.nanoTime();
        Path outputDirectory = OUTPUT_DIRECTORY.resolve("sequential");

        for (Path image : images) {
            ImageResult result = ImageProcessor.processImage(image, outputDirectory, "Sequential");
            results.add(result);
            statistics.register(result);
        }
        return (System.nanoTime() - startTime) / 1_000_000;
    }

    private static long runWithRawThreads(List<Path> images) throws InterruptedException {
        long startTime = System.nanoTime();
        Path outputDirectory = OUTPUT_DIRECTORY.resolve("raw_threads");
        List<Thread> workers = new ArrayList<>();

        int index = 1;
        for (Path image : images) {
            String workerName = String.format("image_worker_%02d", index++);
            Thread worker = new Thread(() -> {
                ImageResult result = ImageProcessor.processImage(image, outputDirectory, "Raw threads");
                results.add(result);
                statistics.register(result);
            }, workerName);
            workers.add(worker);
            worker.start();
        }

        for (Thread worker : workers) worker.join();
        return (System.nanoTime() - startTime) / 1_000_000;
    }

    private static long runWithExecutor(List<Path> images) throws InterruptedException {
        long startTime = System.nanoTime();
        Path outputDirectory = OUTPUT_DIRECTORY.resolve("executor");
        ExecutorService executor = Executors.newFixedThreadPool(POOL_SIZE);

        for (Path image : images) {
            executor.submit(new ImageJob(image, outputDirectory, results, statistics));
        }
        executor.shutdown();

        try {
            if (!executor.awaitTermination(30, TimeUnit.MINUTES)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException error) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
            throw error;
        }
        return (System.nanoTime() - startTime) / 1_000_000;
    }

    private static long runWithCallables(List<Path> images) throws InterruptedException {
        long startTime = System.nanoTime();

        Path outputDirectory = OUTPUT_DIRECTORY.resolve("callable");
        ExecutorService executor = Executors.newFixedThreadPool(POOL_SIZE);
        List<Future<ImageResult>> futures = new ArrayList<>();

        try {
            for (Path image : images)
                futures.add(executor.submit(new ImageCallable(image, outputDirectory)));

            for (Future<ImageResult> future : futures) {
                ImageResult result = future.get();
                results.add(result);
                statistics.register(result);
            }

            executor.shutdown();
            if (!executor.awaitTermination(30, TimeUnit.MINUTES))
                executor.shutdownNow();
        } catch (ExecutionException error) {
            executor.shutdownNow();
            Throwable cause = error.getCause();
            System.err.println("Error during callable execution: "
                + (cause != null ? cause.getMessage() : error.getMessage()));
        } catch (InterruptedException error) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
            throw error;
        }
        return (System.nanoTime() - startTime) / 1_000_000;
    }

    private static long runWithCompletableFutures(List<Path> images) {
        long startTime = System.nanoTime();

        Path outputDirectory = OUTPUT_DIRECTORY.resolve("completable_future");
        AtomicInteger progress = new AtomicInteger();
        int totalImages = images.size();
        List<CompletableFuture<ImageResult>> futures = new ArrayList<>();

        for (Path image : images) {
            CompletableFuture<ImageResult> future = CompletableFuture
                    .supplyAsync(() -> ImageProcessor.processImage(image, outputDirectory, "CompletableFuture"))
                    .thenApply(result -> {
                        int done = progress.incrementAndGet();
                        System.out.println("Future progress " + done + "/" + totalImages);
                        return result;
                    });
            futures.add(future);
        }
        CompletableFuture<Void> allFutures = CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
        allFutures.join();
        for (CompletableFuture<ImageResult> future : futures) {
            ImageResult result = future.join();
            results.add(result);
            statistics.register(result);
        }
        return (System.nanoTime() - startTime) / 1_000_000;
    }

    private static void resetSharedData() {
        results.clear();
        statistics.reset();
    }
}
