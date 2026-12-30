package Ross.Modules.render;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * Everything one owner created on the GPU, so that it can all be freed together.
 *
 * <pre>{@code
 * shader = gpu.own(new SkyShader(), SkyShader::exit);
 * }</pre>
 *
 * GL thread only.
 */
public final class GpuScope {

    private final Deque<Runnable> owned = new ArrayDeque<>();

    /** Records how to free {@code resource} and returns it. */
    public <T> T own(T resource, Consumer<? super T> free) {
        owned.push(() -> free.accept(resource));
        return resource;
    }

    /** Frees everything, newest first. */
    public void free() {
        while (!owned.isEmpty()) owned.pop().run();
    }
}
