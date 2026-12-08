package com.jira.vrplayer

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

internal object AppColors {
    val background = Color.rgb(15, 16, 22)
    val surface = Color.rgb(28, 30, 40)
    val raised = Color.rgb(40, 42, 55)
    val stroke = Color.rgb(55, 58, 76)
    val text = Color.rgb(246, 245, 251)
    val muted = Color.rgb(177, 181, 202)
    val accent = Color.rgb(190, 184, 255)
    val onAccent = Color.rgb(25, 20, 55)
}

internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

internal fun Context.panel(color: Int, corner: Int = 14, border: Int? = null) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(corner).toFloat()
    border?.let { setStroke(dp(1), it) }
}

internal fun Context.label(value: String, size: Float, color: Int = AppColors.text, bold: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        includeFontPadding = false
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

internal fun Context.action(
    caption: String,
    backgroundColor: Int = AppColors.surface,
    foregroundColor: Int = AppColors.text,
    onClick: () -> Unit
) = Button(this).apply {
    text = caption
    textSize = 13f
    isAllCaps = false
    letterSpacing = 0f
    setTextColor(foregroundColor)
    minWidth = 0
    minimumWidth = 0
    minHeight = dp(48)
    minimumHeight = dp(48)
    setPadding(dp(10), 0, dp(10), 0)
    stateListAnimator = null
    background = RippleDrawable(
        ColorStateList.valueOf(0x26FFFFFF), panel(backgroundColor), panel(Color.WHITE)
    )
    setOnClickListener { onClick() }
}

internal enum class AppPage { BROWSER, MEDIA, SETTINGS }

internal class PlayerChrome(
    private val context: Context,
    onPage: (AppPage) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onNavigate: (String) -> Unit,
    onVr: () -> Unit,
    onExternal: () -> Unit,
    onWideView: () -> Boolean,
    onBilibiliSite: () -> Unit
) {
    var headsetPointer = false
    val root = object : FrameLayout(context) {
        override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? =
            if (headsetPointer) PointerIcon.getSystemIcon(context, PointerIcon.TYPE_NULL)
            else super.onResolvePointerIcon(event, pointerIndex)
    }.apply { setBackgroundColor(AppColors.background) }
    val normal = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val content = FrameLayout(context)
    private val browserBar = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(4), 0, context.dp(4), 0)
    }
    val address = searchInput("Search or URL", onNavigate)
    private var url = ""
    private var searchDraft = ""
    private var currentPage = AppPage.BROWSER
    private var browserFullscreen = false
    private var videoFound = false
    private val loadProgress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        progressTintList = ColorStateList.valueOf(AppColors.accent)
        visibility = View.GONE
    }
    private val navigation = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(6), context.dp(6), context.dp(6), context.dp(8))
        setBackgroundColor(AppColors.background)
    }
    private val fullscreenBar = LinearLayout(context).apply {
        gravity = Gravity.END
        setPadding(context.dp(8), context.dp(6), context.dp(8), context.dp(6))
    }
    private val tabs = listOf(
        AppPage.BROWSER to context.action("Browser") { onPage(AppPage.BROWSER) },
        AppPage.MEDIA to context.action("Media") { onPage(AppPage.MEDIA) },
        AppPage.SETTINGS to context.action("VR settings") { onPage(AppPage.SETTINGS) }
    )
    private val vrButton = context.action("Enter VR", AppColors.accent, AppColors.onAccent, onVr)
    private val barVr = context.action("VR", AppColors.raised, AppColors.accent, onVr)

    init {
        root.addView(normal, FrameLayout.LayoutParams(-1, -1))
        fun barButton(text: String, description: String, click: () -> Unit) =
            context.action(text, AppColors.background, onClick = click).apply {
                contentDescription = description
                textSize = 16f
                setPadding(0, 0, 0, 0)
            }
        browserBar.addView(barButton("‹", "Back", onBack), LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
        browserBar.addView(barButton("⌂", "Browser home", onHome), LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
        browserBar.addView(address, LinearLayout.LayoutParams(0, context.dp(38), 1f))
        browserBar.addView(barVr, LinearLayout.LayoutParams(context.dp(70), context.dp(48)))
        val more = barButton("⋮", "Browser menu") {}
        more.setOnClickListener {
            PopupMenu(context, more).apply {
                menu.add("Media").setOnMenuItemClickListener { onPage(AppPage.MEDIA); true }
                menu.add("VR settings").setOnMenuItemClickListener { onPage(AppPage.SETTINGS); true }
                menu.add("Open in browser or app").setOnMenuItemClickListener { onExternal(); true }
                menu.add("Toggle wide web view").setOnMenuItemClickListener { onWideView(); true }
                if (Uri.parse(url).host?.let { it == "bilibili.tv" || it.endsWith(".bilibili.tv") } == true) {
                    menu.add("Switch Bilibili site layout").setOnMenuItemClickListener { onBilibiliSite(); true }
                }
                show()
            }
        }
        browserBar.addView(more, LinearLayout.LayoutParams(context.dp(44), context.dp(48)))
        address.setOnFocusChangeListener { _, focused ->
            if (focused) {
                address.setText(url)
                address.selectAll()
                barVr.text = "Go"
                barVr.contentDescription = "Go"
                barVr.setOnClickListener { onNavigate(address.text.toString()) }
            } else {
                renderAddress()
                applyWatchLabel()
                barVr.setOnClickListener { onVr() }
            }
        }
        normal.addView(browserBar)
        normal.addView(loadProgress, LinearLayout.LayoutParams(-1, context.dp(2)))
        fullscreenBar.addView(context.action("Close fullscreen", onClick = onBack))
        fullscreenBar.addView(context.action("Enter VR", AppColors.accent, AppColors.onAccent, onVr),
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = context.dp(8) })
        normal.addView(fullscreenBar)
        normal.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        tabs.forEach { (_, view) -> navigation.addView(view, weightedButton()) }
        navigation.addView(vrButton, weightedButton())
        normal.addView(navigation)
        update(AppPage.BROWSER, false, false)
    }

    private fun weightedButton() = LinearLayout.LayoutParams(0, context.dp(48), 1f).apply {
        marginStart = context.dp(4)
        marginEnd = context.dp(4)
    }

    fun update(page: AppPage, fullscreen: Boolean, canEnterVr: Boolean) {
        currentPage = page
        browserFullscreen = fullscreen
        browserBar.visibility = if (page == AppPage.BROWSER && !fullscreen && canEnterVr) View.VISIBLE else View.GONE
        setProgress(loadProgress.progress)
        navigation.visibility = if (fullscreen || browserBar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        fullscreenBar.visibility = if (fullscreen) View.VISIBLE else View.GONE
        vrButton.visibility = if (canEnterVr) View.VISIBLE else View.GONE
        applyWatchLabel()
        tabs.forEach { (tab, view) ->
            val color = if (tab == page) AppColors.raised else AppColors.background
            view.background = RippleDrawable(
                ColorStateList.valueOf(0x26FFFFFF), context.panel(color), context.panel(Color.WHITE)
            )
            view.isSelected = tab == page
            view.setTextColor(if (tab == page) AppColors.accent else AppColors.muted)
        }
    }

    fun setVideoFound(found: Boolean) {
        if (videoFound == found) return
        videoFound = found
        applyWatchLabel()
    }

    private fun applyWatchLabel() {
        vrButton.text = when {
            currentPage != AppPage.BROWSER -> "Enter VR"
            videoFound || browserFullscreen -> "Watch in VR"
            else -> "VR Browser"
        }
        if (!address.hasFocus()) {
            barVr.text = if (videoFound) "Watch" else "VR"
            barVr.contentDescription = if (videoFound) "Watch in VR" else "VR Browser"
        }
    }

    fun setUrl(value: String) {
        url = value
        if (!address.hasFocus()) renderAddress()
    }

    private fun renderAddress() {
        address.setText(Uri.parse(url).host?.removePrefix("www.") ?: url)
    }

    fun setProgress(progress: Int) {
        loadProgress.progress = progress
        loadProgress.visibility = if (browserBar.visibility == View.VISIBLE && progress in 1..99) View.VISIBLE else View.GONE
    }

    fun searchInput(hintText: String, submit: (String) -> Unit) = EditText(context).apply {
        isSingleLine = true
        hint = hintText
        textSize = 14f
        setTextColor(AppColors.text)
        setHintTextColor(AppColors.muted)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        background = context.panel(AppColors.surface, 16, AppColors.stroke)
        setPadding(context.dp(14), 0, context.dp(14), 0)
        setSelectAllOnFocus(true)
        setOnEditorActionListener { _, id, _ ->
            if (id != EditorInfo.IME_ACTION_GO) return@setOnEditorActionListener false
            submit(text.toString())
            true
        }
    }

    fun browserHome(onNavigate: (String) -> Unit, onGoogle: () -> Unit, onHeadset: () -> Unit): View {
        val (scroll, body) = column()
        val wide = context.resources.configuration.screenWidthDp >= 600
        val intro = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val entry = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        if (wide) {
            body.orientation = LinearLayout.HORIZONTAL
            body.gravity = Gravity.CENTER_VERTICAL
            body.addView(intro, LinearLayout.LayoutParams(0, -2, .92f).apply { marginEnd = context.dp(24) })
            body.addView(entry, LinearLayout.LayoutParams(0, -2, 1.08f))
        } else {
            body.addView(intro, spacing(top = 0))
            body.addView(entry, spacing(top = 26))
        }
        val badge = context.label("J", 25f, AppColors.onAccent, true).apply {
            gravity = Gravity.CENTER
            background = context.panel(AppColors.accent, 16)
        }
        intro.addView(badge, LinearLayout.LayoutParams(context.dp(50), context.dp(50)))
        intro.addView(context.label("Jira VR Player", 33f, bold = true), spacing(top = 16))
        intro.addView(context.label("Find a film. Watch it in your headset.", 16f, AppColors.muted), spacing(top = 8))
        val search = searchInput("Search Google or enter a website", onNavigate).apply {
            setText(searchDraft)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                    searchDraft = text?.toString().orEmpty()
                }
                override fun afterTextChanged(text: Editable?) = Unit
            })
        }
        entry.addView(search, spacing(top = 0, height = 54))
        val buttons = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        buttons.addView(context.action("Search", AppColors.accent, AppColors.onAccent) { onNavigate(search.text.toString()) },
            LinearLayout.LayoutParams(0, context.dp(48), 1f).apply { marginEnd = context.dp(10) })
        buttons.addView(context.action("Open Google", AppColors.raised, onClick = onGoogle),
            LinearLayout.LayoutParams(0, context.dp(48), 1f))
        entry.addView(buttons, spacing(top = 12))
        entry.addView(context.action("Browse in VR", AppColors.raised, AppColors.accent, onHeadset),
            spacing(top = 10, height = 48))
        return scroll
    }

    fun mediaHome(onVideo: () -> Unit, onPhoto: () -> Unit, onStream: () -> Unit): View {
        val (scroll, body) = column()
        body.addView(context.label("Media", 32f, bold = true))
        body.addView(context.action("Open a video from this phone", onClick = onVideo), spacing(top = 22, height = 58))
        body.addView(context.action("Open a photo or panorama", onClick = onPhoto), spacing(top = 10, height = 58))
        body.addView(context.action("Open a direct stream URL", onClick = onStream), spacing(top = 10, height = 58))
        return scroll
    }

    private fun column(): Pair<ScrollView, LinearLayout> {
        val scroll = ScrollView(context).apply { isFillViewport = true }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(24), context.dp(24), context.dp(24), context.dp(24))
        }
        scroll.addView(body, FrameLayout.LayoutParams(-1, -2))
        return scroll to body
    }

    private fun spacing(top: Int, height: Int = -2) =
        LinearLayout.LayoutParams(-1, if (height < 0) height else context.dp(height)).apply {
            topMargin = context.dp(top)
        }
}
