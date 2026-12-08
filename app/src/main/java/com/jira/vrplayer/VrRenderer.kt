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
    @Volatile var showBrowserPage = false
    @Volatile var alignmentGrid = false
    @Volatile var eyeTest = 0
    @Volatile var steadyPicture = false
    var browserSource = false
    var bufferWidth=1920; var bufferHeight=1080
    @Volatile internal var profile = VrProfile()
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
    private fun halfSize(inputAspect: Float, zoom: Float, format: Packing, wide: Boolean): Pair<Float,Float> {
        val aspect = format.eyeAspect(inputAspect)
        val w = min(if (wide) .98f else .90f,
            (if (wide) .96f else .78f)*aspect/eyeAspect.coerceAtLeast(.1f))*zoom
        return w to (w*eyeAspect/aspect.coerceAtLeast(.1f))
    }
    // Coordinates at the center gaze ray in the source, for flat mono WebView hit testing.
    fun gazeUv(p: Pose): Pair<Float,Float>? {
        if (!showBrowserPage || alignmentGrid) return null
        val settings = profile
        return BrowserPlane.fixedGaze(p, eyeAspect, sourceAspect, settings.webZoom, settings.distortion)
    }
    override fun onDrawFrame(unused: GL10?) {
        if (frame.getAndSet(false)) {
            try { surfaceTexture?.updateTexImage(); surfaceTexture?.getTransformMatrix(transform); hasFrame=true } catch (_: RuntimeException) { hasFrame=false }
        }
        GL.glClear(GL.GL_COLOR_BUFFER_BIT); if (!hasFrame && !alignmentGrid) return
        val scenePacking = if (showBrowserPage || alignmentGrid) Packing.MONO else packing
        val sceneProjection = if (showBrowserPage || alignmentGrid) Projection.FLAT else projection
        val videoOnly = browserSource && (scenePacking != Packing.MONO || sceneProjection != Projection.FLAT)
        val region = if (browserSource && !showBrowserPage) browserVideoRegion else null
        if (videoOnly && region == null) return
        GL.glUseProgram(program); val loc=GL.glGetAttribLocation(program,"aPos")
        GL.glEnableVertexAttribArray(loc); vertices.position(0); GL.glVertexAttribPointer(loc,2,GL.GL_FLOAT,false,0,vertices)
        GL.glActiveTexture(GL.GL_TEXTURE0); GL.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture); GL.glUniform1i(uniform("uTex"),0)
        GL.glUniformMatrix4fv(uniform("uTransform"),1,false,transform,0)
        val settings = profile
        val p=pose()
        val inputAspect = if (alignmentGrid) 4f/3f else region?.aspect ?: sourceAspect
        val (w,h)=halfSize(inputAspect, settings.zoom, scenePacking, !alignmentGrid && !showBrowserPage)
        GL.glUniform2f(uniform("uHalf"),w,h); GL.glUniform1f(uniform("uAspect"),eyeAspect)
        GL.glUniform2f(uniform("uPose"),if (showBrowserPage) 0f else p.yaw,if (showBrowserPage) 0f else p.pitch)
        GL.glUniform1i(uniform("uFollow"),if(alignmentGrid || steadyPicture || settings.headLocked && !showBrowserPage)1 else 0)
        GL.glUniform1i(uniform("uProjection"),sceneProjection.ordinal); GL.glUniform1i(uniform("uPacking"),scenePacking.textureLayout)
        GL.glUniform1i(uniform("uGrid"), if (alignmentGrid) 1 else 0)
        GL.glUniform1i(uniform("uCinema"), if (showBrowserPage || alignmentGrid) 0 else 1)
        GL.glUniform1i(uniform("uSpatialBrowser"), if (showBrowserPage && !alignmentGrid) 1 else 0)
        val panelWidth = BrowserPlane.WIDTH * settings.webZoom
        GL.glUniform2f(uniform("uWebSize"), panelWidth, panelWidth / sourceAspect)
        GL.glUniform3f(uniform("uWebSpace"), BrowserPlane.DEPTH, BrowserPlane.HALF_IPD, BrowserPlane.VERTICAL_TAN)
        GL.glUniform1f(uniform("uDistortion"),settings.distortion)
        GL.glUniform1f(uniform("uFovScale"),tan(settings.panoramaFov * (PI.toFloat() / 360f)))
        if (region == null) {
            GL.glUniform4f(uniform("uRegion"), 0f, 0f, 1f, 1f)
        } else {
            GL.glUniform4f(uniform("uRegion"), region.left, 1f - region.top - region.height, region.width, region.height)
        }
        for(eye in 0..1) {
            val left=if(eye==0)0 else width/2; val ew=if(eye==0)width/2 else width-width/2
            val alignment = settings.eye(eye)
            GL.glUniform2f(uniform("uEyeCenter"), 2f * alignment.x, -2f * alignment.y)
            GL.glUniform1f(uniform("uColorFringe"), if (eye == 0) settings.leftColor else settings.rightColor)
            GL.glUniform1i(uniform("uEyeMasked"), if (alignmentGrid && eyeTest != 0 && eyeTest != eye + 1) 1 else 0)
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
            uniform vec2 uHalf,uPose,uEyeCenter,uWebSize; uniform float uAspect,uDistortion,uFovScale;
            uniform vec3 uWebSpace;
            uniform float uColorFringe;
            uniform int uProjection,uPacking,uEye,uFollow,uGrid,uCinema,uSpatialBrowser,uEyeMasked; varying vec2 vPos;
            const float PI=3.14159265;
            vec3 room(vec2 p) {
                float wall = exp(-1.8 * dot(p * vec2(1.0, 1.5),p * vec2(1.0,1.5)));
                float horizon = smoothstep(-0.85,-0.30,p.y);
                float carpet = .022 * exp(-12.0*abs(p.y + .67)) * (1.0 - abs(p.x));
                return mix(vec3(.025,.028,.046),vec3(.06,.08,.13),wall*horizon) + carpet;
            }
            vec4 calibration(vec2 uv) {
                vec2 marks = abs(fract(uv*8.0 + .5)-.5);
                float lines = 1.0 - smoothstep(.004,.014,min(marks.x,marks.y));
                vec2 center = abs(uv-vec2(.5));
                vec2 edge = min(uv,1.0-uv);
                float axis = 1.0 - smoothstep(.0015,.0045,min(center.x,center.y));
                float ring = 1.0 - smoothstep(.002,.005,abs(length((uv-.5)*vec2(1.333,1.0))-.16));
                float border = 1.0 - smoothstep(.003,.009,min(edge.x,edge.y));
                float ink = mix(.035,.25,lines);
                return vec4(vec3(mix(ink, .92,max(max(axis,ring),border))),1.0);
            }
            vec3 browserRoom(vec3 origin, vec3 ray) {
                vec3 ambient = mix(vec3(.032,.035,.067),vec3(.065,.092,.14),smoothstep(-.3,.55,ray.y));
                if(ray.y<-.06){
                    vec2 floorPoint=(origin+ray*((-1.12-origin.y)/ray.y)).xz;
                    vec2 seams=abs(fract(floorPoint*.50+.5)-.5);
                    float line=1.0-smoothstep(.006,.028,min(seams.x,seams.y));
                    float fade=exp(-.35*length(floorPoint));
                    ambient=mix(ambient,vec3(.08,.13,.18),line*fade*.38);
                }
                return ambient;
            }
            void main(){
                if(uEyeMasked==1){gl_FragColor=vec4(0,0,0,1);return;}
                vec2 p=vPos-uEyeCenter;
                p*=1.0+uDistortion*dot(p,p);
                vec2 uv;
                if(uSpatialBrowser==1){
                    float yaw=radians(uPose.x), pitch=radians(uPose.y);
                    vec3 d=vec3(p.x*uAspect*uWebSpace.z,p.y*uWebSpace.z,1.0);
                    d=vec3(d.x,cos(pitch)*d.y+sin(pitch)*d.z,-sin(pitch)*d.y+cos(pitch)*d.z);
                    d=vec3(cos(yaw)*d.x+sin(yaw)*d.z,d.y,-sin(yaw)*d.x+cos(yaw)*d.z);
                    vec3 o=(uEye==0?-uWebSpace.y:uWebSpace.y)*vec3(cos(yaw),0.0,-sin(yaw));
                    if(d.z<=.001){gl_FragColor=vec4(browserRoom(o,normalize(d)),1.0);return;}
                    vec2 hit=(o+d*((uWebSpace.x-o.z)/d.z)).xy;
                    uv=vec2(.5)+hit/uWebSize;
                    if(any(lessThan(uv,vec2(0.0)))||any(greaterThan(uv,vec2(1.0)))){
                        vec2 frame=abs(hit)-.5*uWebSize;
                        vec3 bg=browserRoom(o,normalize(d));
                        if(max(frame.x,frame.y)<.028) bg=vec3(.22,.24,.34);
                        gl_FragColor=vec4(bg,1.0);return;
                    }
                } else if(uProjection==0){
                    if(uFollow==0) p+=uPose/45.0;
                    if(uCinema==1) p.y += .035*p.x*p.x;
                    uv=vec2(0.5)+p/(2.0*uHalf);
                    if(any(lessThan(uv,vec2(0.0)))||any(greaterThan(uv,vec2(1.0)))){
                        gl_FragColor=vec4(uCinema==1?room(vPos):vec3(0.0),1.0);return;
                    }
                    if(uGrid==1){
                        vec2 fringe=(uv-.5)*dot(p,p)*uColorFringe;
                        gl_FragColor=vec4(calibration(uv+fringe).r,calibration(uv).g,calibration(uv-fringe).b,1.0);
                        return;
                    }
                } else {
                    vec3 d=normalize(vec3(p.x*uAspect*uFovScale,p.y*uFovScale,-1.0));
                    float t=radians(uPose.y); float a=radians(uPose.x);
                    d=vec3(d.x,cos(t)*d.y-sin(t)*d.z,sin(t)*d.y+cos(t)*d.z);
                    d=vec3(cos(a)*d.x-sin(a)*d.z,d.y,sin(a)*d.x+cos(a)*d.z);
                    float lon=atan(d.x,-d.z); float lat=asin(clamp(d.y,-1.0,1.0));
                    if(uProjection==1 && abs(lon)>PI*0.5){gl_FragColor=vec4(0,0,0,1);return;}
                    uv=vec2(0.5+lon/(uProjection==1?PI:2.0*PI),0.5+lat/PI);
                }
                vec2 size=vec2(uPacking==1?.5:1.0,uPacking==2?.5:1.0);
                vec2 start=vec2(uPacking==1?float(uEye)*.5:0.0,uPacking==2?float(1-uEye)*.5:0.0);
                vec2 center=uRegion.xy+uRegion.zw*(start+uv*size);
                vec4 color=texture2D(uTex,(uTransform*vec4(center,0.0,1.0)).xy);
                if(abs(uColorFringe)>.0001 && uProjection==0){
                    vec2 fringe=(uv-.5)*dot(p,p)*uColorFringe;
                    vec2 red=uRegion.xy+uRegion.zw*(start+clamp(uv+fringe,0.0,1.0)*size);
                    vec2 blue=uRegion.xy+uRegion.zw*(start+clamp(uv-fringe,0.0,1.0)*size);
                    color.r=texture2D(uTex,(uTransform*vec4(red,0.0,1.0)).xy).r;
                    color.b=texture2D(uTex,(uTransform*vec4(blue,0.0,1.0)).xy).b;
                }
                gl_FragColor=color;
            }
        """
    }
}
