import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class ProcessingStatistics {
    /*
     * Por qué value.set(value.get() + 1) tiene race condition:
     * Leer con get() y escribir con set(valor + 1) son dos operaciones separadas
     * (no indivisibles / no atómicas). Si dos hilos ejecutan value.get() al mismo
     * tiempo cuando el contador vale 5, ambos leen 5, calculan 6 y llaman a set(6):
     * se pierde uno de los incrementos. En cambio, incrementAndGet() realiza la
     * lectura, el incremento y la actualización como una única operación atómica.
     */

    private final AtomicInteger completedImages = new AtomicInteger();
    private final AtomicInteger failedImages = new AtomicInteger();
    private final AtomicLong accumulatedTaskTime = new AtomicLong();

    public void register(ImageResult result) {
        if (result.successful()) completedImages.incrementAndGet();
        else failedImages.incrementAndGet();
        accumulatedTaskTime.addAndGet(result.elapsedMilliseconds());
    }

    public void reset() {
        completedImages.set(0);
        failedImages.set(0);
        accumulatedTaskTime.set(0);
    }

    public int getCompletedImages() {
        return completedImages.get();
    }

    public int getFailedImages() {
        return failedImages.get();
    }

    public long getAccumulatedTaskTime() {
        return accumulatedTaskTime.get();
    }
}
