package com.jira.vrplayer

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20 as GL
import android.opengl.GLSurfaceView
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

class VrRenderer(private val pose: () -> Pose, private val ready: (Surface) -> Unit) : GLSurfaceView.Renderer {
    @Volatile var packing = Packing.MONO
    @Volatile var projection = Projection.FLAT
    @Volatile var sourceAspect = 16f/9f
    @Volatile var browserVideoRegion: VideoRegion? = null
    var browserSource = false
    var bufferWidth=1920; var bufferHeight=1080
    @Volatile var followHead = false
    @Volatile var zoom = 1f
    @Volatile var distortion = 0f
    @Volatile var eyeOffset = 0f
    @Volatile private var eyeAspect = 1f
    private var width = 1; private var height = 1
    private var program = 0; private var texture = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var surface: Surface? = null
    private val frame = AtomicBoolean(false)
    private var hasFrame = false
    private val transform = FloatArray(16)
    private val vertices = ByteBuffer.allocateDirect(8*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f)); position(0)
    }
    private fun shader(type: Int, source: String): Int {
        val id = GL.glCreateShader(type); GL.glShaderSource(id, source); GL.glCompileShader(id)
        val ok = IntArray(1); GL.glGetShaderiv(id, GL.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { GL.glGetShaderInfoLog(id) }; return id
    }
    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        surface?.release(); surfaceTexture?.release(); hasFrame = false; frame.set(false)
        val v = shader(GL.GL_VERTEX_SHADER, VERTEX); val f = shader(GL.GL_FRAGMENT_SHADER, FRAGMENT)
        program = GL.glCreateProgram(); GL.glAttachShader(program,v); GL.glAttachShader(program,f); GL.glLinkProgram(program)
        val ok = IntArray(1); GL.glGetProgramiv(program, GL.GL_LINK_STATUS, ok,0)
        check(ok[0] != 0) { GL.glGetProgramInfoLog(program) }; GL.glDeleteShader(v); GL.glDeleteShader(f)
        val ids = IntArray(1); GL.glGenTextures(1,ids,0); texture = ids[0]
        GL.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture)
        GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL.GL_TEXTURE_MIN_FILTER,GL.GL_LINEAR)
        GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL.GL_TEXTURE_MAG_FILTER,GL.GL_LINEAR)
        GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL.GL_TEXTURE_WRAP_S,GL.GL_CLAMP_TO_EDGE)
        GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL.GL_TEXTURE_WRAP_T,GL.GL_CLAMP_TO_EDGE)
        surfaceTexture = SurfaceTexture(texture).apply {
            setDefaultBufferSize(bufferWidth,bufferHeight)
            setOnFrameAvailableListener { frame.set(true) }
        }
        surface = Surface(requireNotNull(surfaceTexture)); ready(requireNotNull(surface))
        GL.glClearColor(0f,0f,0f,1f)
    }
    override fun onSurfaceChanged(unused: GL10?, w: Int, h: Int) { width=w; height=h; eyeAspect = (w/2f)/h.coerceAtLeast(1) }
    private fun uniform(name: String) = GL.glGetUniformLocation(program,name)
    private fun halfSize(inputAspect: Float): Pair<Float,Float> {
        val aspect = packing.eyeAspect(inputAspect)
        val w = min(.90f, .78f*aspect/eyeAspect.coerceAtLeast(.1f))*zoom
        return w to (w*eyeAspect/aspect.coerceAtLeast(.1f))
    }
    // Coordinates at the center gaze ray in the source, for flat mono WebView hit testing.
    fun gazeUv(p: Pose): Pair<Float,Float>? {
        // A shifted image has a different center ray in each eye. Until the HUD shares
        // calibrated optical centers, suppress clicks rather than activate a wrong link.
        if (projection != Projection.FLAT || packing != Packing.MONO || abs(eyeOffset) > .0001f) return null
        val (w,h)=halfSize(sourceAspect); val x=if(followHead) 0f else p.yaw/45f; val y=if(followHead) 0f else p.pitch/45f
        val u=.5f+x/(2*w); val v=.5f-y/(2*h)
        return if (u in 0f..1f && v in 0f..1f) u to v else null
    }
    override fun onDrawFrame(unused: GL10?) {
        if (frame.getAndSet(false)) {
            try { surfaceTexture?.updateTexImage(); surfaceTexture?.getTransformMatrix(transform); hasFrame=true } catch (_: RuntimeException) { hasFrame=false }
        }
        GL.glClear(GL.GL_COLOR_BUFFER_BIT); if (!hasFrame) return
        val videoOnly = browserSource && (packing != Packing.MONO || projection != Projection.FLAT)
        val region = if (videoOnly) browserVideoRegion ?: return else null
        GL.glUseProgram(program); val loc=GL.glGetAttribLocation(program,"aPos")
        GL.glEnableVertexAttribArray(loc); vertices.position(0); GL.glVertexAttribPointer(loc,2,GL.GL_FLOAT,false,0,vertices)
        GL.glActiveTexture(GL.GL_TEXTURE0); GL.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture); GL.glUniform1i(uniform("uTex"),0)
        GL.glUniformMatrix4fv(uniform("uTransform"),1,false,transform,0)
        val p=pose(); val (w,h)=halfSize(region?.aspect ?: sourceAspect)
        GL.glUniform2f(uniform("uHalf"),w,h); GL.glUniform1f(uniform("uAspect"),eyeAspect)
        GL.glUniform2f(uniform("uPose"),p.yaw,p.pitch)
        GL.glUniform1i(uniform("uFollow"),if(followHead)1 else 0)
        GL.glUniform1i(uniform("uProjection"),projection.ordinal); GL.glUniform1i(uniform("uPacking"),packing.textureLayout)
        GL.glUniform1f(uniform("uDistortion"),distortion); GL.glUniform1f(uniform("uEyeOffset"),eyeOffset)
        if (region == null) {
            GL.glUniform4f(uniform("uRegion"), 0f, 0f, 1f, 1f)
        } else {
            GL.glUniform4f(uniform("uRegion"), region.left, 1f - region.top - region.height, region.width, region.height)
        }
        for(eye in 0..1) {
            val left=if(eye==0)0 else width/2; val ew=if(eye==0)width/2 else width-width/2
            GL.glViewport(left,0,ew,height); GL.glUniform1i(uniform("uEye"),eye); GL.glDrawArrays(GL.GL_TRIANGLE_STRIP,0,4)
        }
        GL.glDisableVertexAttribArray(loc)
    }
    fun release() { surface?.release(); surface=null; surfaceTexture?.release(); surfaceTexture=null; if(program!=0)GL.glDeleteProgram(program); if(texture!=0)GL.glDeleteTextures(1,intArrayOf(texture),0) }
    companion object {
        private const val VERTEX = """
            attribute vec2 aPos; varying vec2 vPos;
            void main(){ vPos=aPos; gl_Position=vec4(aPos,0.0,1.0); }
        """
        private const val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uTex; uniform mat4 uTransform;
            uniform vec4 uRegion;
            uniform vec2 uHalf,uPose; uniform float uAspect,uDistortion,uEyeOffset;
            uniform int uProjection,uPacking,uEye,uFollow; varying vec2 vPos;
            const float PI=3.14159265;
            void main(){
                vec2 p=vPos; p.x+= (uEye==0?-uEyeOffset:uEyeOffset);
                p*=1.0+uDistortion*dot(p,p);
                vec2 uv;
                if(uProjection==0){
                    if(uFollow==0) p+=uPose/45.0;
                    uv=vec2(0.5)+p/(2.0*uHalf);
                    if(any(lessThan(uv,vec2(0.0)))||any(greaterThan(uv,vec2(1.0)))){gl_FragColor=vec4(0,0,0,1);return;}
                } else {
                    vec3 d=normalize(vec3(p.x*uAspect,p.y,-1.0));
                    float t=radians(uPose.y); float a=radians(uPose.x);
                    d=vec3(d.x,cos(t)*d.y-sin(t)*d.z,sin(t)*d.y+cos(t)*d.z);
                    d=vec3(cos(a)*d.x-sin(a)*d.z,d.y,sin(a)*d.x+cos(a)*d.z);
                    float lon=atan(d.x,-d.z); float lat=asin(clamp(d.y,-1.0,1.0));
                    if(uProjection==1 && abs(lon)>PI*0.5){gl_FragColor=vec4(0,0,0,1);return;}
                    uv=vec2(0.5+lon/(uProjection==1?PI:2.0*PI),0.5+lat/PI);
                }
                if(uPacking==1) uv.x=(uv.x+float(uEye))*0.5;
                if(uPacking==2) uv.y=(uv.y+float(1-uEye))*0.5;
                uv=uRegion.xy+uv*uRegion.zw;
                gl_FragColor=texture2D(uTex,(uTransform*vec4(uv,0.0,1.0)).xy);
            }
        """
    }
}
