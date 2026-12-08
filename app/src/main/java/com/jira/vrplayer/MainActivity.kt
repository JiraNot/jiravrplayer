package com.jira.vrplayer

import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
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
    private enum class Source { WEB, VIDEO, PHOTO, GRID }
    private var source=Source.WEB
    private var sourceBeforeGrid = Source.WEB
    private var page = AppPage.BROWSER
    private var browserHome = true
    private var mediaHome = true
    private var waitingForLandscape = false
    private var settingsScroll = 0
    private lateinit var chrome: PlayerChrome
    private val root get() = chrome.root
    private val normal get() = chrome.normal
    private val content get() = chrome.content
    private lateinit var browserRoot: FrameLayout
    private lateinit var web: WebView
    private lateinit var mobileAgent: String
    private var desktopBilibili = true
    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var photo: ImageView
    private val grid by lazy {
        ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(AppColors.background)
            setImageBitmap(makeAlignmentGrid())
        }
    }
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
    private lateinit var settingsStore: VrSettingsStore
    private var settings = VrSettings()
    private var settingsView: ScrollView? = null
    private var startingPanel: HeadsetPage? = null
    private var headsetPage: HeadsetPage? = null
    private var browserClicksArmed = false
    private var recenterPending = false
    private var returnFromSettings: HeadsetPage? = null
    private var gridVisible = false
    private var mousePrimary = false
    private var headsetQuery = ""
    private var headsetKeyset = 0
    private var headsetSearchOnYouTube = false
    private var headsetSearchOnBilibili = false
    private var detectedVideo = false
    private var foreground = false
    private var websiteStartCommand: Int? = null
    private val voiceSearch by lazy { VoiceSearch(this) }
    private var voiceFromHeadset = false
    private var microphonePrompt = false
    private var theaterScrollAttempt = -1
    private var wideWebView = true
    private var resumedTheaterToken = -1
    private var collectionReturn: HeadsetPage? = null
    private var missingVideoRegionSince = 0L
    private var playbackHelpTitle = ""
    private var playbackHelpDetail = ""
    private var collectionComments = false
    private var collectionIndex = 0
    private var collectionItems = emptyList<Pair<String, String>>()
    private val collectionScript by lazy {
        assets.open("browser-theater-content.js").bufferedReader().use { it.readText() }
    }
    private val packing get() = if (source == Source.GRID) Packing.MONO else settings.packing
    private val projection get() = if (source == Source.GRID) Projection.FLAT else settings.projection
    private var vr=false; private var generation=0
    private var browserCommandId=0
    private val browserControlScript by lazy {
        assets.open("browser-video-controls.js").bufferedReader().use { it.readText() }
    }
    private val browserRegionScript by lazy {
        assets.open("browser-video-region.js").bufferedReader().use { it.readText() }
    }
    private val browserStatusScript by lazy {
        assets.open("browser-video-status.js").bufferedReader().use { it.readText() }
    }
    private val detectVideo = object : Runnable {
        override fun run() {
            if (foreground && source == Source.WEB && page == AppPage.BROWSER && !browserHome) {
                val expectedUrl = web.url
                web.evaluateJavascript(browserStatusScript) { result ->
                    if (web.url == expectedUrl && !browserHome && source == Source.WEB) {
                        val state = result?.let { runCatching { JSONObject(it) }.getOrNull() }
                        setDetectedVideo(state != null)
                        overlay?.setPlayback(state?.optDouble("time") ?: 0.0, state?.optDouble("duration") ?: 0.0)
                        if (vr && headsetPage == null) when (state?.optString("issue")) {
                            "app-required" -> showPlaybackHelp("This site is asking you to open its app",
                                "The web player is paused. Continue in the provider app.")
                            "media-error" -> showPlaybackHelp("The website could not play this video",
                                "Check the website player or open it outside VR.")
                        }
                    }
                }
            }
            root.postDelayed(this, 1000L)
        }
    }
    private val vw=1920; private val vh=1080
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tracker=HeadTracker(this){windowManager.defaultDisplay.rotation}
        settingsStore = VrSettingsStore(this)
        settings = settingsStore.load()
        wideWebView = getPreferences(MODE_PRIVATE).getBoolean("wideWebView", true)
        chrome = PlayerChrome(this, ::showPage, ::browserBack, ::showBrowserHome, ::navigate,
            ::onVrButton, ::openExternal, ::toggleWideWebView, ::toggleBilibiliSite)
        setContentView(root)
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
        renderPage()
        root.post(detectVideo)
    }
    private fun fill()=FrameLayout.LayoutParams(-1,-1)
    private fun toggleWideWebView(): Boolean {
        wideWebView = !wideWebView
        getPreferences(MODE_PRIVATE).edit().putBoolean("wideWebView", wideWebView).apply()
        applyWebViewport()
        toast(if (wideWebView) "Wide web view" else "Website's original view")
        return wideWebView
    }

    private fun applyWebViewport() {
        if (browserHome || source != Source.WEB) return
        applyWebTextSize()
        val wide = wideWebView && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            (!vr || renderer?.showBrowserPage == true)
        web.evaluateJavascript("""
            (function(wide, theater) {
                const head = document.head;
                if (!head) return;
                const youtube = location.hostname === 'm.youtube.com';
                let layout = head.querySelector('style[data-jira-theater]');
                if (youtube && theater && !layout) {
                    layout = document.createElement('style');
                    layout.setAttribute('data-jira-theater', '');
                    layout.textContent = 'ytm-mobile-topbar-renderer:not(:has(video)), #header-bar:not(:has(video)) { visibility: hidden !important; }';
                    head.append(layout);
                } else if (!theater) {
                    layout?.remove();
                }
                let meta = head.querySelector('meta[name=viewport]');
                if (wide) {
                    if (!meta) {
                        meta = document.createElement('meta');
                        meta.name = 'viewport';
                        meta.setAttribute('data-jira-created', '');
                        head.append(meta);
                    }
                    if (!meta.hasAttribute('data-jira-original')) {
                        meta.setAttribute('data-jira-original', meta.getAttribute('content') || '');
                    }
                    meta.content = 'width=1120';
                } else if (meta?.hasAttribute('data-jira-created')) {
                    meta.remove();
                } else if (meta?.hasAttribute('data-jira-original')) {
                    meta.content = meta.getAttribute('data-jira-original');
                    meta.removeAttribute('data-jira-original');
                }
            })($wide, ${vr && headsetPage == null})
        """.trimIndent(), null)
    }
    private fun openExternal(url: String = web.url.orEmpty()) {
        val uri = Uri.parse(url)
        if (uri.scheme != "https" || uri.host.isNullOrEmpty()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: android.content.ActivityNotFoundException) {
            toast("No browser is available")
        }
    }

    private fun startVoiceSearch(inHeadset: Boolean) {
        voiceFromHeadset = inHeadset
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            microphonePrompt = true
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 201)
            return
        }
        listenForSearch(inHeadset)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 201) return
        microphonePrompt = false
        if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            root.post { listenForSearch(voiceFromHeadset && vr) }
        } else {
            toast("Microphone permission is required for voice search")
        }
    }

    private fun listenForSearch(inHeadset: Boolean) {
        voiceSearch.start(
            { message -> if (inHeadset) overlay?.showMessage(message) else toast(message) },
            { words ->
                if (inHeadset && vr) {
                    setHeadsetSearchProvider()
                    headsetQuery = words
                    showHeadsetPanel(HeadsetPage.KEYBOARD)
                } else navigate(words)
            }
        )
    }
    private fun detach(v:View){(v.parent as? ViewGroup)?.removeView(v)}
    private fun configureWeb(){
        mobileAgent = web.settings.userAgentString
        desktopBilibili = getPreferences(MODE_PRIVATE).getBoolean("desktopBilibili", true)
        web.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;mediaPlaybackRequiresUserGesture=true;allowFileAccess=false;allowContentAccess=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;setSupportMultipleWindows(false);useWideViewPort=true;loadWithOverviewMode=true}
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                if (!request.isForMainFrame) return request.url.scheme !in setOf("https", "about", "blob", "data")
                val uri = request.url
                if (uri.scheme != "https") return true
                if (updateBrowserAgent(uri)) {
                    view.loadUrl(uri.toString())
                    return true
                }
                if (uri.host == "accounts.google.com" && request.hasGesture()) {
                    openExternal(uri.toString())
                    return true
                }
                return false
            }
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                renderer?.browserVideoRegion = null
                setDetectedVideo(false)
                overlay?.rearmBrowserPage()
                if (!browserHome && Uri.parse(url).scheme == "https") chrome.setUrl(url)
            }
            override fun onPageFinished(view:WebView,url:String){
                if(!browserHome && Uri.parse(url).scheme == "https") chrome.setUrl(url)
                applyWebViewport()
            }
        }
        web.webChromeClient=object:WebChromeClient(){
            override fun onProgressChanged(view: WebView, newProgress: Int) { chrome.setProgress(newProgress) }
            override fun onShowCustomView(view:View,callback:WebChromeClient.CustomViewCallback){
                if(customView!=null || source!=Source.WEB || page!=AppPage.BROWSER || browserHome){callback.onCustomViewHidden();return}
                renderer?.browserVideoRegion = null
                customView=view;customCallback=callback;detach(view);web.visibility=View.INVISIBLE;browserRoot.addView(view,fill())
                setBrowserGaze(false)
                updateChrome()
            }
            override fun onHideCustomView(){
                hideCustom()
                if (headsetPage == HeadsetPage.BROWSER) setBrowserGaze(browserClicksArmed)
            }
        }
    }
    private fun hideCustom(){customView?.let{detach(it);renderer?.browserVideoRegion=null};customView=null;web.visibility=View.VISIBLE;val cb=customCallback;customCallback=null;cb?.onCustomViewHidden();updateChrome()}
    private fun showPage(next: AppPage) {
        if (waitingForLandscape || vr) return
        if (page == AppPage.SETTINGS && next == page) return
        if (next == AppPage.BROWSER) {
            select(Source.WEB)
            return
        }
        pauseBrowser()
        hideCustom()
        player.pause()
        page = next
        if (next == AppPage.MEDIA) mediaHome = true
        renderPage()
    }
    private fun showBrowserHome() {
        pauseBrowser()
        hideCustom()
        browserHome = true
        setDetectedVideo(false)
        chrome.setUrl("")
        select(Source.WEB)
    }
    private fun browserBack() {
        if (customView != null) {
            hideCustom()
        } else if (!browserHome && web.canGoBack()) {
            web.goBack()
        } else if (!browserHome) {
            showBrowserHome()
        }
    }
    private fun select(s:Source){
        if(vr || waitingForLandscape) return
        if(s!=Source.VIDEO)player.clearMediaItems()
        if(s!=Source.WEB){pauseBrowser();hideCustom();web.onPause()} else web.onResume()
        source=s
        page = if (s == Source.WEB) AppPage.BROWSER else AppPage.MEDIA
        if (page == AppPage.MEDIA) mediaHome = false
        renderPage()
    }
    private fun renderPage() {
        content.removeAllViews()
        settingsView = null
        val view = when (page) {
            AppPage.BROWSER -> if (browserHome) chrome.browserHome(
                ::navigate, { navigate("https://www.google.com/") }, ::startBrowserInHeadset
            ) else browserRoot
            AppPage.MEDIA -> if (mediaHome) chrome.mediaHome({ pick("video/*",101) }, { pick("image/*",102) }, ::streamDialog)
                else if (source == Source.VIDEO) playerView else photo
            AppPage.SETTINGS -> VrSettingsPage(this, { settings }, ::updateSettings, ::previewGrid, ::restoreSettings)
                .view(settingsScroll).also { settingsView = it }
        }
        detach(view)
        content.addView(view, fill())
        currentAspect = when (source) {
            Source.WEB -> 16f/9f
            Source.VIDEO -> videoAspect
            Source.PHOTO -> photoAspect
            Source.GRID -> 4f/3f
        }
        updateChrome()
    }
    private fun updateChrome() {
        chrome.update(page, page == AppPage.BROWSER && !browserHome && customView != null,
            page == AppPage.BROWSER && !browserHome || page == AppPage.MEDIA && !mediaHome)
    }
    private fun navigate(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val uri = when {
            text.startsWith("https://", true) -> Uri.parse(text).normalizeScheme()
            text.contains("://") -> { toast("HTTPS websites only"); return }
            text.none(Char::isWhitespace) && text.substringBefore('/').contains('.') -> Uri.parse("https://$text")
            else -> Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q", text).build()
        }
        if (uri.host.isNullOrBlank()) { toast("Invalid website address"); return }
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(root.windowToken, 0)
        currentFocus?.clearFocus()
        hideCustom()
        browserHome = false
        chrome.setUrl(uri.toString())
        select(Source.WEB)
        loadWebPage(uri)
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
    private fun updateSettings(value: VrSettings) {
        settings = value
        settingsStore.save(value)
        applySettings()
        overlay?.updateProfile(value.profile)
        applyWebTextSize()
    }

    private fun applyWebTextSize() {
        val percent = if (vr && renderer?.showBrowserPage == true) settings.profile.webTextPercent else 100
        if (web.settings.textZoom != percent) web.settings.textZoom = percent
    }
    private fun restoreSettings() {
        settingsScroll = 0
        updateSettings(VrSettings())
        renderPage()
    }
    private fun applySettings(){
        renderer?.let {
            it.packing=packing
            it.projection=projection
            it.profile=if(source==Source.GRID) settings.profile.copy(headLocked=true) else settings.profile
        }
    }
    private fun previewGrid() {
        if (vr || waitingForLandscape) return
        settingsScroll = settingsView?.scrollY ?: 0
        sourceBeforeGrid = source
        source = Source.GRID
        currentAspect = 4f / 3f
        startingPanel = HeadsetPage.LENSES
        enterVr()
    }
    private fun startBrowserInHeadset() {
        if (browserHome) navigate("https://www.google.com/")
        startingPanel = HeadsetPage.BROWSER
        enterVr()
    }
    private fun setDetectedVideo(found: Boolean) {
        if (detectedVideo == found) return
        detectedVideo = found
        chrome.setVideoFound(found)
        if (headsetPage == HeadsetPage.BROWSER) showHeadsetPanel(HeadsetPage.BROWSER)
    }

    private fun onVrButton() {
        if (source != Source.WEB) enterVr()
        else if (customView != null || detectedVideo) requestWebsiteVideo(false)
        else startBrowserInHeadset()
    }

    private fun requestWebsiteVideo(alreadyInVr: Boolean) {
        if (source != Source.WEB || waitingForLandscape) return
        val commandId = ++browserCommandId
        val currentGeneration = generation
        web.evaluateJavascript("$browserControlScript('Play if paused', $commandId)") { result ->
            if (!foreground || generation != currentGeneration || browserCommandId != commandId || source != Source.WEB ||
                page != AppPage.BROWSER) return@evaluateJavascript
            if (result == "\"no-video\"" && customView == null) {
                if (!alreadyInVr) startBrowserInHeadset()
                else showPlaybackHelp("No video available to VR", "Open the website to check or start its player.")
                return@evaluateJavascript
            }
            if (alreadyInVr) {
                showHeadsetPanel(null)
                showBrowserCommandResult(commandId, generation, result, 0)
            } else {
                websiteStartCommand = commandId
                enterVr()
            }
        }
    }
    private fun enterVr(){
        if (vr || waitingForLandscape) return
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        if (resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            waitingForLandscape = true
            return
        }
        showVr()
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (waitingForLandscape && newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            root.post {
                if (waitingForLandscape) {
                    waitingForLandscape = false
                    showVr()
                }
            }
        } else if (vr && newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            root.post { if (vr) { tracker.recenter(); overlay?.reset() } }
        } else if (!vr && page == AppPage.BROWSER && browserHome && currentFocus !is EditText) {
            renderPage()
        }
        applyWebViewport()
    }
    private fun showVr(){
        vr=true;val token=++generation;tracker.recenter()
        if(!tracker.available)toast("No rotation-vector sensor: tracking unavailable")
        normal.visibility=View.GONE;immersive(true)
        if(source==Source.VIDEO)playerView.player=null
        chrome.headsetPointer = true
        val hiddenPointer = PointerIcon.getSystemIcon(this, PointerIcon.TYPE_NULL)
        val layer=FrameLayout(this);layer.tag="vrLayer";root.addView(layer,fill())
        layer.pointerIcon = hiddenPointer
        val r=VrRenderer({tracker.pose}){surface->runOnUiThread{if(vr&&token==generation){try{attachSurface(surface)}catch(e:Exception){toast("VR display failed: ${e.message}");exitVr()}}}}
        renderer=r;r.sourceAspect=currentAspect;r.browserSource=source==Source.WEB
        when (source) {
            Source.PHOTO -> { r.bufferWidth=photoWidth; r.bufferHeight=photoHeight }
            Source.GRID -> { r.bufferWidth=960; r.bufferHeight=720 }
            else -> Unit
        }
        applySettings()
        gridVisible = source == Source.GRID
        r.alignmentGrid = gridVisible
        gl=GLSurfaceView(this).apply{setEGLContextClientVersion(2);preserveEGLContextOnPause=true;setRenderer(r);renderMode=GLSurfaceView.RENDERMODE_CONTINUOUSLY}
        layer.addView(gl,fill())
        overlay=GazeOverlay(this, {tracker.pose}, projection, settings.profile,
            { eye -> settings.profile.eye(eye) }, ::handleCommand, ::clickBrowser, ::vrEvent,
            source==Source.WEB || source==Source.VIDEO, source==Source.WEB, source==Source.GRID,
            ::handleHeadsetAction, { field -> settings.readout(field) }) { p ->
            if (source==Source.WEB && customView==null) r.gazeUv(p) else null
        }
        layer.addView(overlay,fill())
        overlay?.pointerIcon = hiddenPointer
        gl?.pointerIcon = hiddenPointer
        layer.setOnClickListener { if (overlay?.returnToGaze() != true) scheduleRecenter() }
        val initialPanel = startingPanel ?: if (websiteStartCommand == null && settings.websiteGaze && source==Source.WEB && customView==null)
            HeadsetPage.BROWSER else null
        startingPanel = null
        showHeadsetPanel(initialPanel)
        if(source==Source.WEB) refreshBrowserRegion(r, token)
        websiteStartCommand?.let { commandId ->
            websiteStartCommand = null
            root.postDelayed({ pollBrowserCommand(commandId, token, 0) }, 400L)
        }
        vrEvent("entered ${source.name}")
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        if (handleMouse(event)) true else super.dispatchGenericMotionEvent(event)

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (vr && event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            val hud = overlay ?: return super.dispatchTouchEvent(event)
            hud.moveMouse(event)
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                mousePrimary = event.buttonState == 0 || event.buttonState and MotionEvent.BUTTON_PRIMARY != 0
            }
            if (event.actionMasked == MotionEvent.ACTION_UP && mousePrimary) {
                mousePrimary = false
                hud.clickMouse()
            }
            if (event.actionMasked == MotionEvent.ACTION_CANCEL) mousePrimary = false
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun handleMouse(event: MotionEvent): Boolean {
        if (!vr || !event.isFromSource(InputDevice.SOURCE_MOUSE)) return false
        val hud = overlay ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> hud.moveMouse(event)
            MotionEvent.ACTION_SCROLL -> {
                hud.moveMouse(event)
                if (headsetPage == HeadsetPage.BROWSER) {
                    val amount = (-event.getAxisValue(MotionEvent.AXIS_VSCROLL) * 240).toInt().coerceIn(-720, 720)
                    web.evaluateJavascript("window.scrollBy(0,$amount)", null)
                }
            }
            MotionEvent.ACTION_BUTTON_RELEASE -> when (event.actionButton) {
                MotionEvent.BUTTON_SECONDARY -> {
                    hud.moveMouse(event)
                    hud.toggleControls()
                }
                MotionEvent.BUTTON_TERTIARY -> hud.returnToGaze()
                else -> Unit
            }
            else -> return false
        }
        return true
    }
    private fun showHeadsetPanel(next: HeadsetPage?) {
        val previous = headsetPage
        headsetPage = next
        missingVideoRegionSince = 0L
        val browser = next == HeadsetPage.BROWSER
        if (browser && customView != null) hideCustom()
        val browsing = browser || next == HeadsetPage.KEYBOARD ||
            (next != null && returnFromSettings == HeadsetPage.BROWSER)
        renderer?.showBrowserPage = browsing
        applyWebViewport()
        renderer?.steadyPicture = next != null && !browsing && projection == Projection.FLAT
        overlay?.gazeEnabled = browser && browserClicksArmed
        if (browsing) overlay?.videoRegionUnavailable = false
        val layout = next?.let {
            if (it == HeadsetPage.PLAYBACK_HELP) HeadsetPanels.playbackHelp(playbackHelpTitle, playbackHelpDetail)
            else HeadsetPanels.layout(it, headsetKeyset, returnFromSettings == HeadsetPage.BROWSER)
        }?.let { panel ->
            val host = Uri.parse(web.url.orEmpty()).host.orEmpty()
            val hasLists = host == "youtube.com" || host.endsWith(".youtube.com") ||
                host == "bilibili.tv" || host.endsWith(".bilibili.tv") ||
                host == "bilibili.com" || host.endsWith(".bilibili.com")
            if (!browser) panel else panel.copy(buttons = panel.buttons.filter {
                when (it.event) {
                    HeadsetEvent.LIST -> hasLists
                    HeadsetEvent.MOVIE -> detectedVideo || customView != null
                    else -> true
                }
            }.map {
                if (it.event == HeadsetEvent.WEB_CLICK) it.copy(
                    text = if (browserClicksArmed) "Clicks on" else "Clicks off", primary = browserClicksArmed
                ) else it
            })
        }
        val searchHint = (when {
            headsetSearchOnYouTube -> "Search YouTube"
            headsetSearchOnBilibili -> "Search Bilibili"
            else -> "Search Google or enter HTTPS"
        }) +
            " · " + HeadsetPanels.keysetLabel(headsetKeyset)
        overlay?.present(layout, headsetQuery, searchHint)
        if (browser && previous != next) overlay?.showMessage("Tilt up, down or sideways · Mouse right-click")
    }

    private fun showPlaybackHelp(title: String, detail: String) {
        if (!vr || source != Source.WEB || headsetPage == HeadsetPage.PLAYBACK_HELP) return
        playbackHelpTitle = title
        playbackHelpDetail = detail
        browserCommandId++
        showHeadsetPanel(HeadsetPage.PLAYBACK_HELP)
        vrEvent("playback help")
    }

    private fun openLiveSettings() {
        returnFromSettings = headsetPage.takeIf { it == HeadsetPage.BROWSER }
        showHeadsetPanel(HeadsetPage.SETTINGS)
    }

    private fun closeLiveSettings() {
        if (source != Source.GRID) {
            gridVisible = false
            renderer?.alignmentGrid = false
        }
        val destination = returnFromSettings
        returnFromSettings = null
        showHeadsetPanel(destination)
    }

    private fun handleHeadsetAction(button: HeadsetButton) {
        if (!vr) return
        vrEvent("headset ${button.event.name}")
        when (button.event) {
            HeadsetEvent.MOVIE -> requestWebsiteVideo(true)
            HeadsetEvent.CLOSE -> if (headsetPage == HeadsetPage.COLLECTION) showHeadsetPanel(collectionReturn)
                else closeLiveSettings()
            HeadsetEvent.EXIT -> exitVr()
            HeadsetEvent.BROWSER -> showHeadsetPanel(HeadsetPage.BROWSER)
            HeadsetEvent.SEARCH -> {
                setHeadsetSearchProvider()
                headsetQuery = ""
                showHeadsetPanel(HeadsetPage.KEYBOARD)
            }
            HeadsetEvent.YOUTUBE -> loadInHeadset("https://m.youtube.com/")
            HeadsetEvent.BILIBILI -> loadInHeadset("https://www.bilibili.tv/")
            HeadsetEvent.VOICE -> startVoiceSearch(true)
            HeadsetEvent.OPEN_EXTERNAL -> {
                val url = web.url.orEmpty()
                exitVr()
                openExternal(url)
            }
            HeadsetEvent.RECENTER -> scheduleRecenter()
            HeadsetEvent.WEB_CLICK -> {
                browserClicksArmed = !browserClicksArmed
                showHeadsetPanel(HeadsetPage.BROWSER)
                overlay?.showMessage(if (browserClicksArmed) "Look at a link and hold" else "Website clicks off")
            }
            HeadsetEvent.LIST, HeadsetEvent.COMMENTS -> {
                if (headsetPage != HeadsetPage.COLLECTION) collectionReturn = headsetPage
                loadCollection(button.event == HeadsetEvent.COMMENTS, 0)
            }
            HeadsetEvent.NEXT -> loadCollection(collectionComments, collectionIndex + 1)
            HeadsetEvent.ITEM -> collectionItems.getOrNull(button.delta)?.second?.let(::loadInHeadset)
            HeadsetEvent.BACK -> if (customView!=null) {
                hideCustom()
                showHeadsetPanel(HeadsetPage.BROWSER)
            } else if (web.canGoBack()) web.goBack()
            HeadsetEvent.UP, HeadsetEvent.DOWN -> {
                val direction = if (button.event == HeadsetEvent.UP) -1 else 1
                web.evaluateJavascript("window.scrollBy(0, $direction * Math.round(window.innerHeight * .72))", null)
            }
            HeadsetEvent.SETTINGS -> if (headsetPage == HeadsetPage.BROWSER) openLiveSettings()
                else showHeadsetPanel(HeadsetPage.SETTINGS)
            HeadsetEvent.LENSES -> showHeadsetPanel(HeadsetPage.LENSES)
            HeadsetEvent.EYES -> showHeadsetPanel(HeadsetPage.EYES)
            HeadsetEvent.PICTURE -> showHeadsetPanel(HeadsetPage.PICTURE)
            HeadsetEvent.WEB_VIEW -> showHeadsetPanel(HeadsetPage.WEB_VIEW)
            HeadsetEvent.CONTROLS -> showHeadsetPanel(HeadsetPage.CONTROLS)
            HeadsetEvent.GRID -> {
                if (source != Source.GRID) gridVisible = !gridVisible
                renderer?.alignmentGrid = gridVisible
                renderer?.eyeTest = 0
            }
            HeadsetEvent.TEST_EYE -> renderer?.let { target ->
                gridVisible = true
                target.alignmentGrid = true
                target.eyeTest = (target.eyeTest + 1) % 3
                overlay?.showMessage(listOf("Both eyes", "Left eye", "Right eye")[target.eyeTest])
            }
            HeadsetEvent.KEYSET -> {
                headsetKeyset = HeadsetPanels.nextKeyset(headsetKeyset)
                showHeadsetPanel(HeadsetPage.KEYBOARD)
            }
            HeadsetEvent.TYPE, HeadsetEvent.DELETE, HeadsetEvent.SPACE -> {
                headsetQuery = when (button.event) {
                    HeadsetEvent.DELETE -> headsetQuery.dropLast(1)
                    HeadsetEvent.SPACE -> headsetQuery + " "
                    else -> headsetQuery + button.text
                }.take(180)
                showHeadsetPanel(HeadsetPage.KEYBOARD)
            }
            HeadsetEvent.SUBMIT -> submitHeadsetSearch()
            HeadsetEvent.ADJUST -> button.field?.let {
                updateSettings(settings.adjust(it, button.delta))
                vrEvent("live setting ${it.name}")
            }
        }
    }

    private fun loadCollection(comments: Boolean, requestedPage: Int) {
        if (source != Source.WEB || !vr) return
        val token = generation
        val url = web.url
        showHeadsetPanel(HeadsetPage.COLLECTION)
        web.evaluateJavascript(collectionScript) { raw ->
            if (!vr || generation != token || web.url != url || headsetPage != HeadsetPage.COLLECTION) return@evaluateJavascript
            val data = raw?.let { runCatching { JSONObject(it) }.getOrNull() }
            val array = data?.optJSONArray(if (comments) "comments" else "links")
            val count = array?.length() ?: 0
            collectionComments = comments
            collectionIndex = if (requestedPage * 4 < count) requestedPage else 0
            collectionItems = (collectionIndex * 4 until minOf(collectionIndex * 4 + 4, count)).mapNotNull { i ->
                if (comments) array?.optString(i)?.let { it to "" }
                else array?.optJSONObject(i)?.let { item ->
                    val target = Uri.parse(item.optString("url"))
                    if (target.scheme == "https" && target.host == Uri.parse(url.orEmpty()).host)
                        item.optString("name") to target.toString()
                    else null
                }
            }
            overlay?.present(HeadsetPanels.collection(collectionItems.map { it.first }, comments,
                (collectionIndex + 1) * 4 < count))
        }
    }

    private fun submitHeadsetSearch() {
        val query = headsetQuery.trim()
        if (query.isEmpty()) return
        val direct = Uri.parse(query).normalizeScheme()
        val destination = when {
            direct.scheme == "https" && !direct.host.isNullOrBlank() -> direct
            headsetSearchOnYouTube -> Uri.parse("https://m.youtube.com/results").buildUpon()
                .appendQueryParameter("search_query", query).build()
            headsetSearchOnBilibili -> Uri.parse("https://www.bilibili.tv/en/search-result").buildUpon()
                .appendQueryParameter("keyword", query).build()
            else -> Uri.parse("https://www.google.com/search").buildUpon()
                .appendQueryParameter("q", query).build()
        }
        loadInHeadset(destination.toString())
    }

    private fun setHeadsetSearchProvider() {
        val host = Uri.parse(web.url.orEmpty()).host.orEmpty()
        headsetSearchOnYouTube = host == "youtube.com" || host.endsWith(".youtube.com")
        headsetSearchOnBilibili = host == "bilibili.tv" || host.endsWith(".bilibili.tv")
    }

    private fun loadInHeadset(url: String) {
        hideCustom()
        chrome.setUrl(url)
        loadWebPage(Uri.parse(url))
        showHeadsetPanel(HeadsetPage.BROWSER)
    }

    private fun loadWebPage(uri: Uri) {
        updateBrowserAgent(uri)
        web.loadUrl(uri.toString())
    }

    private fun updateBrowserAgent(uri: Uri): Boolean {
        val host = uri.host.orEmpty()
        val browser = Regex("Chrome/[0-9.]+").find(mobileAgent)?.value
        val agent = if (desktopBilibili && (host == "bilibili.tv" || host.endsWith(".bilibili.tv")) && browser != null) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $browser Safari/537.36"
        } else mobileAgent
        if (web.settings.userAgentString == agent) return false
        web.settings.userAgentString = agent
        return true
    }

    private fun toggleBilibiliSite() {
        desktopBilibili = !desktopBilibili
        getPreferences(MODE_PRIVATE).edit().putBoolean("desktopBilibili", desktopBilibili).apply()
        web.url?.let { url ->
            if (updateBrowserAgent(Uri.parse(url))) web.reload()
        }
        toast(if (desktopBilibili) "Bilibili desktop site" else "Bilibili mobile site")
    }
    private fun refreshBrowserRegion(target: VrRenderer, token: Int) {
        if (!vr || generation != token) return
        if (virtualDisplay != null && !target.showBrowserPage) {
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
                if (fullscreen == null && detectedVideo &&
                    theaterScrollAttempt != token && headsetPage == null) {
                    theaterScrollAttempt = token
                    web.evaluateJavascript("""
                        (() => {
                            const videos = [...document.querySelectorAll('video')];
                            const video = videos.find(v => v.videoWidth && !v.paused) ||
                                videos.find(v => v.videoWidth);
                            video?.scrollIntoView({block:'center', inline:'center'});
                        })()
                    """.trimIndent(), null)
                }
                val missing = target.browserVideoRegion == null && detectedVideo && !target.alignmentGrid
                overlay?.videoRegionUnavailable = missing && headsetPage == null
                if (missing && headsetPage == null) {
                    val now = SystemClock.uptimeMillis()
                    if (missingVideoRegionSince == 0L) missingVideoRegionSince = now
                    if (now - missingVideoRegionSince >= 5000L) {
                        showPlaybackHelp("The video frame is outside the VR view",
                            "Try the website's fullscreen button before watching in VR.")
                    }
                } else missingVideoRegionSince = 0L
                if (target.browserVideoRegion != null && resumedTheaterToken != token &&
                    headsetPage == null && websiteStartCommand == null) {
                    resumedTheaterToken = token
                    val command = ++browserCommandId
                    web.evaluateJavascript("$browserControlScript('Play if paused', $command)") { status ->
                        showBrowserCommandResult(command, token, status, 0)
                    }
                }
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
        val v=when(source) {
            Source.WEB -> browserRoot
            Source.GRID -> grid
            else -> photo
        }
        detach(v)
        val dm=getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val dw=renderer?.bufferWidth ?: vw
        val dh=renderer?.bufferHeight ?: vh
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
        headsetPage = null
        browserClicksArmed = false
        recenterPending = false
        returnFromSettings = null
        gridVisible = false
        if(source==Source.VIDEO){player.clearVideoSurface();playerView.player=player}else releaseVirtual()
        val r=renderer;gl?.let{g->g.queueEvent{r?.release()};g.onPause()};gl=null;renderer=null;overlay=null
        root.findViewWithTag<View>("vrLayer")?.let{root.removeView(it)}
        chrome.headsetPointer = false
        normal.visibility=View.VISIBLE
        immersive(false)
        if (source == Source.GRID) source = sourceBeforeGrid
        renderPage()
        applyWebViewport()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        vrEvent("exited")
    }
    private fun cancelVrRequest() {
        waitingForLandscape = false
        startingPanel = null
        websiteStartCommand = null
        if (source == Source.GRID) source = sourceBeforeGrid
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        renderPage()
    }
    private fun immersive(on:Boolean){
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (on) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
        }
        window.decorView.systemUiVisibility=if(on) (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE) else 0
    }
    private fun vrEvent(message: String) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Log.d("JiraVr", message)
    }
    private fun handleCommand(action: GazeAction) {
        if (!vr) return
        vrEvent("gaze selected ${action.label}")
        when (action) {
            GazeAction.EXIT -> exitVr()
            GazeAction.RECENTER -> scheduleRecenter()
            GazeAction.SETTINGS -> openLiveSettings()
            GazeAction.BROWSER -> showHeadsetPanel(HeadsetPage.BROWSER)
            GazeAction.COLLECTION -> { collectionReturn = null; loadCollection(false, 0) }
            GazeAction.BACK -> mediaCommand("-10s")
            GazeAction.PLAY_PAUSE -> mediaCommand("Play/Pause")
            GazeAction.FORWARD -> mediaCommand("+10s")
        }
    }

    private fun scheduleRecenter() {
        val hud = overlay ?: return
        if (!vr || recenterPending) return
        recenterPending = true
        val token = generation
        hud.blockInputFor(3200L)
        hud.showMessage("Look straight ahead · 3")
        for (seconds in 1..2) {
            root.postDelayed({
                if (generation == token && recenterPending) hud.showMessage("Look straight ahead · ${3-seconds}")
            }, seconds * 1000L)
        }
        root.postDelayed({
            if (generation != token || !recenterPending) return@postDelayed
            tracker.recenter()
            recenterPending = false
            hud.reset()
            hud.showMessage("Recentered")
            vrEvent("recenter completed")
        }, 3000L)
    }
    private fun setBrowserGaze(on: Boolean) {
        renderer?.showBrowserPage = on
        overlay?.gazeEnabled = on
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
            "\"playing\"","\"paused\"" -> vrEvent("browser result $result")
            "\"seeked\"" -> { vrEvent("browser result seeked"); overlay?.showMessage("Seeked") }
            "\"blocked\"" -> {
                showPlaybackHelp("The site requires its Play button", "Return to the website and press Play there.")
            }
            "\"no-video\"" -> showPlaybackHelp("No video available to VR", "Open the website to check or start its player.")
            "\"pending\"" -> {
                if(attempt>=20){
                    showPlaybackHelp("Video did not start", "Check the website player or open it outside VR.")
                    return
                }
                root.postDelayed({ pollBrowserCommand(commandId, vrGeneration, attempt + 1) }, 150L)
            }
            "\"failed\"" -> showPlaybackHelp("The website could not play this video",
                "Check the website player or open it outside VR.")
            else -> overlay?.showMessage("The website could not complete that command")
        }
    }
    private fun pollBrowserCommand(commandId: Int, vrGeneration: Int, attempt: Int) {
        if (!vr || generation != vrGeneration || browserCommandId != commandId) return
        web.evaluateJavascript("(function(){const s=window.__jiraVrMediaCommand;return s&&s.id===$commandId?s.status:'unavailable';})()") { result ->
            showBrowserCommandResult(commandId, vrGeneration, result, attempt)
        }
    }
    private fun clickBrowser(u:Float,v:Float){
        if(!vr||source!=Source.WEB||customView!=null||headsetPage!=HeadsetPage.BROWSER)return
        vrEvent("website gaze click")
        val x=u*web.width;val y=v*web.height;val now=SystemClock.uptimeMillis()
        val down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0);val up=MotionEvent.obtain(now,now+70,MotionEvent.ACTION_UP,x,y,0)
        try{web.dispatchTouchEvent(down);web.dispatchTouchEvent(up)}finally{down.recycle();up.recycle()}
    }
    private fun toast(s:String){Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}
    override fun onResume(){super.onResume();foreground=true;tracker.start();if(source==Source.WEB)web.onResume()}
    private fun pauseBrowser() {
        web.evaluateJavascript("""
            (function pause(doc) {
                doc.querySelectorAll('video,audio').forEach(media => media.pause());
                for (const frame of doc.querySelectorAll('iframe')) {
                    if (frame.contentDocument) pause(frame.contentDocument);
                }
            })(document)
        """.trimIndent(), null)
    }
    override fun onPause(){
        foreground=false
        voiceSearch.cancel()
        tracker.stop()
        if (!microphonePrompt) {
            if(vr)exitVr() else if(waitingForLandscape)cancelVrRequest()
            player.pause()
            pauseBrowser()
            web.onPause()
        }
        super.onPause()
    }
    override fun onBackPressed(){
        when {
            vr -> exitVr()
            waitingForLandscape -> cancelVrRequest()
            page == AppPage.SETTINGS -> {
                page = if (source == Source.WEB) AppPage.BROWSER else AppPage.MEDIA
                renderPage()
            }
            page == AppPage.MEDIA -> if (mediaHome) select(Source.WEB) else showPage(AppPage.MEDIA)
            !browserHome -> browserBack()
            else -> super.onBackPressed()
        }
    }
    override fun onDestroy(){root.removeCallbacks(detectVideo);if(vr)exitVr();releaseVirtual();playerView.player=null;player.release();hideCustom();detach(web);web.destroy();super.onDestroy()}
}
