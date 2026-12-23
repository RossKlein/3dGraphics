package Ross.Instance.overlay;

import Ross.Modules.Job;
import Ross.Modules.JobProfiler;
import Ross.Modules.Window;
import Ross.Modules.flamegraph.FlameRect;
import Ross.Modules.flamegraph.FlamegraphBuilder;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Mat4f;
import Ross.Modules.models.Model;
import Ross.Modules.models.ModelBuilder;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.shaders.FlatShader;
import Ross.Modules.view.Tick;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Flamegraph profiler overlay, drawn on top of the UI.
 *
 * Controls:
 *   ENTER      — snapshot the current frame and display the flamegraph
 *   BACKSPACE  — clear profiler data and hide the overlay
 *
 * Threading:
 *   update job  — checks key input, builds List&lt;FlameRect&gt; (pure CPU, no GL)
 *   draw()      — rebuilds the GL Model when rects change, then draws it
 */
public class FlamegraphOverlay implements SceneFeature {

    private final Window window;

    private final ModelBuilder  modelBuilder = new ModelBuilder();
    private final InputJob      inputJob     = new InputJob();
    private final FlameRenderer renderer     = new FlameRenderer();

    // Handoff from update thread → render thread.
    // volatile list reference provides a happens-before guarantee so the render
    // thread sees the fully-constructed list contents.
    private volatile List<FlameRect> pendingRects = null;  // non-null = rebuild GL model
    private volatile boolean         resetPending  = false;

    public FlamegraphOverlay(Window window) {
        this.window = window;
    }

    @Override public RenderFeature renderer() { return renderer; }

    // ---- Update (non-GL, frame lane) ---------------------------------------

    @Override
    public List<Job> update(Tick tick) {
        inputJob.input = tick.input();
        return List.of(inputJob);
    }

    private class InputJob extends Job {
        private InputState input;
        private boolean    wasEnterDown = false;

        @Override
        public void code() {
            boolean enterDown = input.isKeyDown(GLFW.GLFW_KEY_ENTER);

            if (enterDown && !wasEnterDown) {
                // Key just pressed — start the unbounded capture buffer.
                JobProfiler.startCapture();
            }

            if (enterDown) {
                // Refresh the visual overlay from the normal ring buffer each tick.
                List<JobProfiler.FlameEvent> ring = JobProfiler.getFlamegraphEvents();
                FlamegraphBuilder builder = new FlamegraphBuilder(ring, window.getW());
                pendingRects = builder.build(ring);
            } else if (wasEnterDown) {
                // Key just released — stop capture and write the full buffer once.
                List<JobProfiler.FlameEvent> full = JobProfiler.stopCapture();
                JobProfiler.dumpToFile(full);
            }

            wasEnterDown = enterDown;

            if (input.isKeyDown(GLFW.GLFW_KEY_BACKSPACE)) {
                resetPending = true;
            }
        }
    }

    // ---- Render (GL thread) ------------------------------------------------

    private class FlameRenderer implements RenderFeature {

        private FlatShader shader;
        // Replaced whenever the rects change, so freed by hand and not one by one through the scope.
        private Model flamegraphModel = null;

        @Override public RenderStage stage() { return RenderStage.UI; }

        @Override
        public void init(GpuScope gpu) {
            shader = gpu.own(new FlatShader(), FlatShader::exit);
            gpu.own(this, FlameRenderer::disposeModel);
        }

        @Override
        public void draw(RenderFrame frame) {

            // Reset takes priority — clears the model before any pending build
            if (resetPending) {
                JobProfiler.reset();
                disposeModel();
                pendingRects = null;
                resetPending  = false;
            }

            // Rebuild GL model from rects produced by the last update job
            List<FlameRect> rects = pendingRects;
            if (rects != null) {
                disposeModel();
                flamegraphModel = FlameRect.buildFlamegraphModel(rects, modelBuilder);
                pendingRects = null; // consume
            }

            if (flamegraphModel == null) return;

            // Pixel-exact orthographic projection, (0,0) at top-left
            Mat4f ortho = new Mat4f().orthographic(0, frame.width(), frame.height(), 0, -1, 1);

            shader.startShader();
            shader.loadTransform(ortho);
            flamegraphModel.draw();
            shader.stopShader();
        }

        private void disposeModel() {
            if (flamegraphModel != null) {
                flamegraphModel.dispose();
                flamegraphModel = null;
            }
        }
    }
}
