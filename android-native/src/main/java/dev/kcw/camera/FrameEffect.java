package dev.kcw.camera;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Surface;
import androidx.camera.core.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.Executor;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/** Surface-only SDR path. CameraX supplies viewport, rotation and mirroring transforms. */
final class FrameEffect implements SurfaceProcessor {
    private static final String VERTEX = """
        attribute vec2 point;
        uniform mat4 transform;
        varying vec2 uv;
        void main(){
            uv = (transform * vec4(point * .5 + .5, 0., 1.)).xy;
            gl_Position = vec4(point, 0., 1.);
        }
        """;
    private static final String FRAGMENT = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        varying vec2 uv;
        uniform samplerExternalOES frame;
        uniform vec4 rgb[3];
        void main(){
            vec4 c = vec4(texture2D(frame, uv).rgb, 1.);
            gl_FragColor = vec4(dot(c,rgb[0]),dot(c,rgb[1]),dot(c,rgb[2]),1.);
        }
        """;
    private final HandlerThread thread = new HandlerThread("Camera color");
    private final Handler handler;
    private final Executor queue;
    private final Runnable failure;
    private final Map<SurfaceOutput, EGLSurface> outputs = new HashMap<>();
    private final float[] input = new float[16], mapped = new float[16];
    private final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder())
            .asFloatBuffer().put(new float[]{-1,-1,1,-1,-1,1,1,1});
    private EGLDisplay display;
    private EGLConfig config;
    private EGLContext context;
    private EGLSurface idle;
    private int inputs, transform, rgb;
    private SurfaceTexture latest;
    private boolean closing, failed;
    private volatile float[] color = Look.shaderRows(null);

    FrameEffect(Runnable onError) {
        failure = onError;
        thread.start();
        handler = new Handler(thread.getLooper());
        queue = handler::post;
    }

    CameraEffect effect() {
        int targets = CameraEffect.PREVIEW | CameraEffect.VIDEO_CAPTURE;
        return new CameraEffect(targets, queue, this, error -> fail()) {};
    }

    void setColor(float[] matrix) { color = Look.shaderRows(matrix); }

    private void fail() {
        if (!failed && !closing) failure.run();
        failed = true;
    }

    private static void check(boolean success) {
        if (!success) throw new IllegalStateException("EGL / shader initialization");
    }

    private int shader(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        int[] ok = new int[1];
        glGetShaderiv(id, GL_COMPILE_STATUS, ok, 0);
        check(ok[0] == GL_TRUE);
        return id;
    }

    private void setup() {
        if (display != null) return;
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        check(eglInitialize(display, null, 0, null, 0));
        EGLConfig[] configs = new EGLConfig[1];
        int[] options = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE,
                EGL_WINDOW_BIT | EGL_PBUFFER_BIT, EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,
                0x3142 /* EGL_RECORDABLE_ANDROID */,1,EGL_NONE};
        check(eglChooseConfig(display, options,0,configs,0,1,new int[1],0) && configs[0] != null);
        config = configs[0];
        context = eglCreateContext(display,config,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        idle = eglCreatePbufferSurface(display,config,new int[]{EGL_WIDTH,1,EGL_HEIGHT,1,EGL_NONE},0);
        check(eglMakeCurrent(display,idle,idle,context));
        int program = glCreateProgram();
        glAttachShader(program, shader(GL_VERTEX_SHADER, VERTEX));
        glAttachShader(program, shader(GL_FRAGMENT_SHADER, FRAGMENT));
        glLinkProgram(program);
        int[] ok = new int[1];
        glGetProgramiv(program, GL_LINK_STATUS, ok, 0);
        check(ok[0] == GL_TRUE);
        glUseProgram(program);
        transform = glGetUniformLocation(program,"transform");
        rgb = glGetUniformLocation(program,"rgb[0]");
        int position = glGetAttribLocation(program,"point");
        quad.rewind();
        glEnableVertexAttribArray(position);
        glVertexAttribPointer(position,2,GL_FLOAT,false,0,quad);
        check(glGetError() == GL_NO_ERROR);
    }

    @Override public void onInputSurface(SurfaceRequest request) {
        if (closing || failed) { request.willNotProvideSurface(); return; }
        try {
            setup();
            int[] id = new int[1];
            glGenTextures(1,id,0);
            int target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
            glBindTexture(target,id[0]);
            glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glTexParameteri(target,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
            glTexParameteri(target,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            SurfaceTexture texture = new SurfaceTexture(id[0]);
            latest = texture;
            Size size = request.getResolution();
            texture.setDefaultBufferSize(size.getWidth(),size.getHeight());
            Surface surface = new Surface(texture);
            inputs++;
            texture.setOnFrameAvailableListener(t -> {
                if (t != latest || closing || failed) return;
                try { draw(t); } catch (RuntimeException error) { fail(); }
            }, handler);
            request.provideSurface(surface,queue,result -> {
                if (latest == texture) latest = null;
                texture.setOnFrameAvailableListener(null);
                surface.release();
                texture.release();
                glDeleteTextures(1,id,0);
                inputs--;
                finish();
            });
        } catch (RuntimeException e) {
            request.willNotProvideSurface();
            fail();
        }
    }

    @Override public void onOutputSurface(SurfaceOutput output) {
        if (closing || failed) { output.close(); return; }
        try {
            setup();
            Surface surface = output.getSurface(queue, event -> remove(output));
            EGLSurface window = eglCreateWindowSurface(display,config,surface,new int[]{EGL_NONE},0);
            check(window != null && window != EGL_NO_SURFACE);
            outputs.put(output,window);
        } catch (RuntimeException e) {
            output.close();
            fail();
        }
    }

    private void draw(SurfaceTexture texture) {
        texture.updateTexImage();
        texture.getTransformMatrix(input);
        glUniform4fv(rgb,3,color,0);
        for (Map.Entry<SurfaceOutput,EGLSurface> entry : outputs.entrySet()) {
            EGLSurface window = entry.getValue();
            if (!eglMakeCurrent(display,window,window,context)) continue;
            SurfaceOutput output = entry.getKey();
            Size size = output.getSize();
            glViewport(0,0,size.getWidth(),size.getHeight());
            output.updateTransformMatrix(mapped,input);
            glUniformMatrix4fv(transform,1,false,mapped,0);
            glDrawArrays(GL_TRIANGLE_STRIP,0,4);
            EGLExt.eglPresentationTimeANDROID(display,window,texture.getTimestamp());
            eglSwapBuffers(display,window);
        }
    }

    private void remove(SurfaceOutput output) {
        EGLSurface surface = outputs.remove(output);
        if (surface == null) return;
        eglMakeCurrent(display,idle,idle,context);
        eglDestroySurface(display,surface);
        output.close();
    }

    void release() {
        handler.post(() -> {
            closing = true;
            for (SurfaceOutput output : new ArrayList<>(outputs.keySet())) remove(output);
            finish();
        });
    }

    private void finish() {
        if (!closing || inputs != 0) return;
        if (display != null) {
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if (idle != null) eglDestroySurface(display,idle);
            if (context != null) eglDestroyContext(display,context);
            eglReleaseThread();
            eglTerminate(display);
        }
        thread.quitSafely();
    }
}
