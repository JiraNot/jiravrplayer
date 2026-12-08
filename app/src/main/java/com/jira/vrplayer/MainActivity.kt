package com.jira.vrplayer

import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.SystemClock
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONObject
import org.json.JSONArray
import kotlin.math.*

@UnstableApi
class MainActivity : Activity() {
    private enum class Source { WEB, VIDEO, PHOTO }
    private var source=Source.WEB
    private lateinit var root: FrameLayout
    private lateinit var normal: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var browserRoot: FrameLayout
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var photo: ImageView
    private lateinit var tracker: HeadTracker
    private var currentAspect=16f/9f
    private var videoAspect=16f/9f
    private var photoAspect=16f/9f
    private var photoWidth=1920; private var photoHeight=1080
    private var customView: View?=null
    private var customCallback: WebChromeClient.CustomViewCallback?=null
    private var gl: GLSurfaceView?=null
    private var renderer: VrRenderer?=null
    private var overlay: GazeOverlay?=null
    private var virtualDisplay: VirtualDisplay?=null
    private var presentation: Presentation?=null
    private var virtualRoot: FrameLayout?=null
    private var packing=Packing.MONO; private var projection=Projection.FLAT
    private var zoom=1f; private var distortion=0f; private var eyeOffset=0f; private var follow=false
    private var vr=false; private var generation=0
    private var browserCommandId=0
    private val browserControlScript by lazy {
        assets.open("browser-video-controls.js").bufferedReader().use { it.readText() }
    }
    private val browserRegionScript by lazy {
        assets.open("browser-video-region.js").bufferedReader().use { it.readText() }
    }
    private val vw=1920; private val vh=1080
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tracker=HeadTracker(this){windowManager.defaultDisplay.rotation}
        root=FrameLayout(this);normal=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(0xFF111923.toInt())}
        root.addView(normal,fill());setContentView(root)
        val nav=HorizontalScrollView(this).apply{isFillViewport=true}
        val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        nav.addView(row);normal.addView(nav)
        fun button(label:String,run:()->Unit){row.addView(Button(this).apply{text=label;isAllCaps=false;setOnClickListener{run()}})}
        button("Jira VR Player"){select(Source.WEB)};button("Back"){if(web.canGoBack())web.goBack()};button("Browser"){select(Source.WEB)}
        button("Video"){pick("video/*",101)};button("Photo"){pick("image/*",102)};button("Stream URL"){streamDialog()}
        button("Modes"){modeDialog()};button("VR SBS"){enterVr()}
        val bar=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        address=EditText(this).apply{isSingleLine=true;hint="https://...";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI;imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_GO}
        bar.addView(address,LinearLayout.LayoutParams(0,-2,1f));bar.addView(Button(this).apply{text="Go";setOnClickListener{navigate()}});normal.addView(bar)
        address.setOnEditorActionListener{_,id,_->if(id==android.view.inputmethod.EditorInfo.IME_ACTION_GO){navigate();true}else false}
        content=FrameLayout(this);normal.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        browserRoot=FrameLayout(this);web=WebView(this);browserRoot.addView(web,fill())
        configureWeb()
        player=ExoPlayer.Builder(this).build();playerView=PlayerView(this).apply{player=this@MainActivity.player;setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)}
        player.addListener(object:Player.Listener{
            override fun onVideoSizeChanged(size:VideoSize){if(size.width>0&&size.height>0){videoAspect=size.width*size.pixelWidthHeightRatio/size.height;if(source==Source.VIDEO){currentAspect=videoAspect;renderer?.sourceAspect=videoAspect}}}
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val message = "Video playback failed (${error.errorCodeName})"
                overlay?.showMessage(message) ?: toast(message)
            }
        })
        photo=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER;setBackgroundColor(android.graphics.Color.BLACK)}
        select(Source.WEB)
        web.loadDataWithBaseURL("https://jira-vr.invalid/", """<html><body style='background:#111923;color:#eef5ff;font:20px sans-serif;padding:32px'><h1>Jira VR Player</h1><p>Enter an HTTPS website, open a video, then tap VR SBS.</p><p>Video / Photo: open local files. Stream URL: direct HTTPS media link.</p><p>Modes: Mono, 3D SBS, Top-Bottom, VR180 or VR360.</p></body></html>""","text/html","UTF-8",null)
    }
    private fun fill()=FrameLayout.LayoutParams(-1,-1)
    private fun detach(v:View){(v.parent as? ViewGroup)?.removeView(v)}
    private fun configureWeb(){
        web.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;mediaPlaybackRequiresUserGesture=true;allowFileAccess=false;allowContentAccess=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;setSupportMultipleWindows(false);useWideViewPort=true;loadWithOverviewMode=true}
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean = request.url.scheme != "https"
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                renderer?.browserVideoRegion = null
            }
            override fun onPageFinished(view:WebView,url:String){if(!address.hasFocus()&&!url.startsWith("https://jira-vr.invalid"))address.setText(url)}
        }
        web.webChromeClient=object:WebChromeClient(){
            override fun onShowCustomView(view:View,callback:WebChromeClient.CustomViewCallback){
                if(customView!=null){callback.onCustomViewHidden();return}
                renderer?.browserVideoRegion = null
                customView=view;customCallback=callback;detach(view);web.visibility=View.INVISIBLE;browserRoot.addView(view,fill())
            }
            override fun onHideCustomView(){hideCustom()}
        }
    }
    private fun hideCustom(){customView?.let{detach(it);renderer?.browserVideoRegion=null};customView=null;web.visibility=View.VISIBLE;val cb=customCallback;customCallback=null;cb?.onCustomViewHidden()}
    private fun select(s:Source){
        if(vr)exitVr()
        if(s!=Source.VIDEO)player.clearMediaItems()
        if(s!=Source.WEB){pauseBrowser();hideCustom();web.onPause()} else web.onResume()
        source=s;content.removeAllViews()
        val v:View=when(s){Source.WEB->browserRoot;Source.VIDEO->playerView;Source.PHOTO->photo}
        detach(v);content.addView(v,fill())
        currentAspect=when(s){Source.WEB->16f/9f;Source.VIDEO->videoAspect;Source.PHOTO->photoAspect}
    }
    private fun navigate(){
        val text=address.text.toString().trim();if(text.isBlank())return
        val url=if(text.startsWith("https://",true))text else if(text.contains("://")){toast("HTTPS only");return}else if(text.contains('.')&&!text.contains(' '))"https://$text" else "https://www.google.com/search?q="+Uri.encode(text)
        if(Uri.parse(url).host.isNullOrBlank()){toast("Invalid URL");return}
        select(Source.WEB);hideCustom();web.loadUrl(url);address.clearFocus();(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(address.windowToken,0)
    }
    private fun pick(type:String,request:Int){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);setType(type)},request)}
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK)return;val uri=data?.data?:return
        when(requestCode){101->play(uri);102->loadPhoto(uri)}
    }
    private fun play(uri:Uri){select(Source.VIDEO);playerView.player=player;player.setMediaItem(MediaItem.fromUri(uri));player.prepare();player.play()}
    private fun loadPhoto(uri:Uri){
        try{
            val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true};contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opts)}
            if(opts.outWidth<=0||opts.outHeight<=0){toast("Unsupported image");return}
            var sample=1;while(max(opts.outWidth,opts.outHeight)/sample>4096)sample*=2
            val bitmap=contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:return
            photoAspect=bitmap.width.toFloat()/bitmap.height;val scale=min(1f,2048f/max(bitmap.width,bitmap.height));photoWidth=(bitmap.width*scale).toInt().coerceAtLeast(1);photoHeight=(bitmap.height*scale).toInt().coerceAtLeast(1);photo.setImageBitmap(bitmap);select(Source.PHOTO)
        }catch(e:Exception){toast("Image: ${e.message}")}
    }
    private fun streamDialog(){val edit=EditText(this).apply{hint="https://...mp4 or .m3u8";isSingleLine=true};android.app.AlertDialog.Builder(this).setTitle("Direct video URL").setView(edit).setPositiveButton("Play"){_,_->val u=Uri.parse(edit.text.toString().trim());if(u.scheme=="https"&&!u.host.isNullOrBlank())play(u)else toast("HTTPS URL required")}.setNegativeButton("Cancel",null).show()}
    private fun modeDialog(){
        val items=arrayOf(
            "2D / Mono", "3D Full SBS", "3D Half SBS", "3D Full Top-Bottom", "3D Half Top-Bottom",
            "Flat screen", "VR180 equirectangular", "VR360 equirectangular", "Head locked: $follow",
            "Zoom +", "Zoom -", "Lens warp +", "Lens warp -", "Eye shift +", "Eye shift -", "Reset settings"
        )
        android.app.AlertDialog.Builder(this).setTitle("VR mode / calibration").setItems(items){_,i->
            when(i){
                0->packing=Packing.MONO
                1->packing=Packing.SBS
                2->packing=Packing.HALF_SBS
                3->packing=Packing.TOP_BOTTOM
                4->packing=Packing.HALF_TOP_BOTTOM
                5->projection=Projection.FLAT
                6->projection=Projection.VR180
                7->projection=Projection.VR360
                8->follow=!follow
                9->zoom=(zoom+.1f).coerceAtMost(1.8f)
                10->zoom=(zoom-.1f).coerceAtLeast(.5f)
                11->distortion=(distortion+.03f).coerceAtMost(.3f)
                12->distortion=(distortion-.03f).coerceAtLeast(-.2f)
                13->eyeOffset=(eyeOffset+.01f).coerceAtMost(.15f)
                14->eyeOffset=(eyeOffset-.01f).coerceAtLeast(-.15f)
                15->{packing=Packing.MONO;projection=Projection.FLAT;zoom=1f;distortion=0f;eyeOffset=0f;follow=false}
            }
            applySettings();toast("$packing / $projection")
        }.show()
    }
    private fun applySettings(){renderer?.let{it.packing=packing;it.projection=projection;it.zoom=zoom;it.distortion=distortion;it.eyeOffset=eyeOffset;it.followHead=follow}}
    private fun enterVr(){
        if(vr)return;vr=true;val token=++generation;tracker.recenter()
        if(!tracker.available)toast("No rotation-vector sensor: tracking unavailable")
        normal.visibility=View.GONE;immersive(true)
        if(source==Source.VIDEO)playerView.player=null
        val layer=FrameLayout(this);layer.tag="vrLayer";root.addView(layer,fill())
        val r=VrRenderer({tracker.pose}){surface->runOnUiThread{if(vr&&token==generation){try{attachSurface(surface)}catch(e:Exception){toast("VR display failed: ${e.message}");exitVr()}}}}
        renderer=r;r.sourceAspect=currentAspect;r.browserSource=source==Source.WEB;if(source==Source.PHOTO){r.bufferWidth=photoWidth;r.bufferHeight=photoHeight};applySettings()
        gl=GLSurfaceView(this).apply{setEGLContextClientVersion(2);preserveEGLContextOnPause=true;setRenderer(r);renderMode=GLSurfaceView.RENDERMODE_CONTINUOUSLY}
        layer.addView(gl,fill())
        overlay=GazeOverlay(this,{tracker.pose},projection,{eyeOffset},::handleCommand,::clickBrowser){p->if(source==Source.WEB&&customView==null)r.gazeUv(p)else null}
        layer.addView(overlay,fill())
        layer.setOnClickListener{tracker.recenter();overlay?.reset()}
        if(source==Source.WEB) refreshBrowserRegion(r, token)
    }
    private fun refreshBrowserRegion(target: VrRenderer, token: Int) {
        if (!vr || generation != token) return
        if (virtualDisplay != null && (packing != Packing.MONO || projection != Projection.FLAT)) {
            val fullscreen = customView
            web.evaluateJavascript("$browserRegionScript(${fullscreen != null}, ${vw.toFloat() / vh})") { result ->
                if (!vr || generation != token || customView !== fullscreen) return@evaluateJavascript
                val values = result?.let { runCatching { JSONArray(it) }.getOrNull() }
                target.browserVideoRegion = values?.takeIf { it.length() == 5 }?.let {
                    VideoRegion(
                        it.optDouble(0).toFloat(), it.optDouble(1).toFloat(), it.optDouble(2).toFloat(),
                        it.optDouble(3).toFloat(), it.optDouble(4).toFloat()
                    ).takeIf { region -> region.valid }
                }
                overlay?.videoRegionUnavailable = target.browserVideoRegion == null
            }
        } else {
            overlay?.videoRegionUnavailable = false
        }
        root.postDelayed({ refreshBrowserRegion(target, token) }, 500L)
    }
    private fun attachSurface(surface:Surface){
        if (!surface.isValid) return
        if(source==Source.VIDEO){player.setVideoSurface(surface);return}
        // An EGL context can be recreated while the VR session is still active.
        // Keep the same display and WebView window and swap only the output surface.
        virtualDisplay?.let { it.surface = surface; return }
        val v=if(source==Source.WEB)browserRoot else photo
        detach(v)
        val dm=getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val dw=if(source==Source.PHOTO)photoWidth else vw;val dh=if(source==Source.PHOTO)photoHeight else vh
        val vd=dm.createVirtualDisplay("JiraVR",dw,dh,resources.displayMetrics.densityDpi,surface,DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION)?:error("Virtual display unavailable")
        virtualDisplay=vd
        val p=Presentation(this,vd.display)
        p.requestWindowFeature(Window.FEATURE_NO_TITLE)
        p.window?.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        val frame=FrameLayout(p.context)
        virtualRoot=frame;frame.addView(v,fill());p.setContentView(frame);presentation=p;p.show();p.window?.setLayout(-1,-1)
    }
    private fun releaseVirtual(){virtualRoot?.removeAllViews();virtualRoot=null;presentation?.dismiss();presentation=null;virtualDisplay?.release();virtualDisplay=null}
    private fun exitVr(){
        if(!vr)return;vr=false;generation++
        if(source==Source.VIDEO){player.clearVideoSurface();playerView.player=player}else releaseVirtual()
        val r=renderer;gl?.let{g->g.queueEvent{r?.release()};g.onPause()};gl=null;renderer=null;overlay=null
        root.findViewWithTag<View>("vrLayer")?.let{root.removeView(it)};normal.visibility=View.VISIBLE;immersive(false);select(source)
    }
    private fun immersive(on:Boolean){window.decorView.systemUiVisibility=if(on) (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE) else 0}
    private fun handleCommand(s:String){
        when(s){
            "Exit VR"->exitVr()
            "Recenter"->{tracker.recenter();overlay?.reset();overlay?.showMessage("Recentered")}
            "SBS Mode"->{packing=Packing.values()[(packing.ordinal+1)%Packing.values().size];applySettings();overlay?.showMessage(packing.name)}
            "Zoom +"->{zoom=(zoom+.1f).coerceAtMost(1.8f);applySettings()}
            "Zoom -"->{zoom=(zoom-.1f).coerceAtLeast(.5f);applySettings()}
            "Gaze click"->{
                overlay?.let {
                    if(it.gazeEnabled){it.gazeEnabled=false;it.showMessage("Gaze click OFF")}
                    else if(source==Source.WEB && customView==null && projection==Projection.FLAT && packing==Packing.MONO && abs(eyeOffset)<.0001f){
                        it.gazeEnabled=true;it.showMessage("Gaze click ON")
                    } else it.showMessage("Gaze needs a flat mono page, eye shift 0")
                }
            }
            "Play/Pause","-10s","+10s"->mediaCommand(s)
        }
    }
    private fun mediaCommand(s:String){
        if(source==Source.VIDEO){when(s){"Play/Pause"->if(player.isPlaying)player.pause()else player.play();"-10s"->player.seekTo((player.currentPosition-10000).coerceAtLeast(0));"+10s"->player.seekTo((player.currentPosition+10000).let{if(player.duration>0)it.coerceAtMost(player.duration)else it})}}
        else if(source==Source.WEB){
            val commandId=++browserCommandId
            val vrGeneration=generation
            web.evaluateJavascript("$browserControlScript(${JSONObject.quote(s)}, $commandId)") { result ->
                showBrowserCommandResult(commandId,vrGeneration,result,0)
            }
        }
    }
    private fun showBrowserCommandResult(commandId:Int,vrGeneration:Int,result:String?,attempt:Int){
        if(!vr || generation!=vrGeneration || browserCommandId!=commandId || source!=Source.WEB)return
        when(result){
            "\"playing\"","\"paused\"","\"seeked\"" -> Unit
            "\"blocked\"" -> overlay?.showMessage("Exit VR and tap the video to allow playback")
            "\"no-video\"" -> overlay?.showMessage("No accessible HTML5 video")
            "\"pending\"" -> {
                if(attempt>=20){overlay?.showMessage("Video did not start; check the website");return}
                web.postDelayed({
                    if(vr && generation==vrGeneration && browserCommandId==commandId){
                        web.evaluateJavascript("(function(){const s=window.__jiraVrMediaCommand;return s&&s.id===$commandId?s.status:'unavailable';})()") { next ->
                            showBrowserCommandResult(commandId,vrGeneration,next,attempt+1)
                        }
                    }
                },150)
            }
            else -> overlay?.showMessage("The website could not complete that command")
        }
    }
    private fun clickBrowser(u:Float,v:Float){
        if(!vr||source!=Source.WEB||customView!=null)return
        val x=u*web.width;val y=v*web.height;val now=SystemClock.uptimeMillis()
        val down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0);val up=MotionEvent.obtain(now,now+70,MotionEvent.ACTION_UP,x,y,0)
        try{web.dispatchTouchEvent(down);web.dispatchTouchEvent(up)}finally{down.recycle();up.recycle()}
    }
    private fun toast(s:String){Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}
    override fun onResume(){super.onResume();tracker.start();if(source==Source.WEB)web.onResume()}
    private fun pauseBrowser() {
        web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(v=>v.pause())", null)
    }
    override fun onPause(){if(vr)exitVr();tracker.stop();player.pause();pauseBrowser();web.onPause();super.onPause()}
    override fun onBackPressed(){if(vr)exitVr()else if(customView!=null)hideCustom()else if(source==Source.WEB&&web.canGoBack())web.goBack()else super.onBackPressed()}
    override fun onDestroy(){if(vr)exitVr();releaseVirtual();playerView.player=null;player.release();hideCustom();detach(web);web.destroy();super.onDestroy()}
}
