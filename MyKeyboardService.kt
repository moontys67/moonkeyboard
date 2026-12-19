package com.moon.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File

class KeyView(context: Context) : TextView(context) {
    var icon: Drawable? = null
    var iconSize = 0

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = icon ?: return
        val l = (width - iconSize) / 2
        val t = (height - iconSize) / 2
        d.setBounds(l, t, l + iconSize, t + iconSize)
        d.draw(canvas)
    }
}

class BgImageView(context: Context) : ImageView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        } else {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
        }
    }
}

class MyKeyboardService : InputMethodService() {

    companion object {
        var instance: MyKeyboardService? = null

        fun commit(text: String) {
            instance?.commit(text)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private lateinit var root: FrameLayout
    private lateinit var bgView: BgImageView
    private lateinit var dimView: BgImageView
    private lateinit var keysHost: FrameLayout
    private lateinit var settingsPanel: ScrollView

    private val keyViews = ArrayList<KeyView>()
    private val rowViews = ArrayList<View>()
    private var shiftKey: KeyView? = null
    private var repeater: Runnable? = null

    private val langs = arrayOf("EN", "RU", "UA")
    private val langCodes = arrayOf("en-US", "ru-RU", "uk-UA")
    private var lang = 1
    private var mode = 0
    private var shift = false
    private var caps = false
    private var showEmoji = false
    private var emojiCat = 0
    private var lastShift = 0L
    private var bgStamp = -1L

    private val emojiTabs = arrayOf("😀", "❤️", "🐱", "🍕", "🌙", "🎉")
    private val emojiSets = arrayOf(
        "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 😉 😍 🥰 😘 😋 😛 😜 🤪 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 😶 😐 😑 😬 🙄 😯 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕",
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 👍 👎 👌 ✌️ 🤞 🤟 🤘 👋 🤚 ✋ 👏 🙌 🙏 💪 👀 🔥 ✨ ⭐ 🌟 💯",
        "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🦉 🦇 🐺 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🐬 🐳 🦈 🐘 🦒 🐑 🐕 🐈 🌵 🌲 🌸 🌻 🍀 🍁",
        "🍎 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥝 🍅 🥑 🥕 🌽 🍞 🧀 🍳 🥞 🍔 🍟 🍕 🌭 🌮 🍣 🍜 🍝 🍦 🍩 🍪 🎂 🍰 🍫 🍬 ☕ 🍵 🍺 🍷 🥂",
        "🌑 🌒 🌓 🌔 🌕 🌖 🌗 🌘 🌙 🌚 🌛 🌜 🌝 🌞 ☀️ ⭐ 🌟 ✨ 💫 ☄️ 🪐 🌍 🌌 ☁️ ⛅ 🌧️ ⚡ ❄️ 🌈 🌠 🚀 🛸 👽 🔭",
        "🎉 🎁 🎈 🎵 🎶 🎮 ⚽ 🏀 📱 💻 📷 💡 🔑 🔒 📌 ✏️ 📚 ✉️ 💰 ⏰ 🚗 ✈️ 🏠 ✅ ❌ ❓ ❗ ⚠️ ➡️ ⬅️ ⬆️ ⬇️"
    )

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun alphaPct(): Int = prefs.getInt("alpha", 55)
    private fun heightDp(): Int = prefs.getInt("height", 50)
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = getSharedPreferences("moon_kb", Context.MODE_PRIVATE)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        root = FrameLayout(this)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF161618.toInt(), 0xFF050506.toInt())
        )

        bgView = BgImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        dimView = BgImageView(this).apply {
            setImageDrawable(ColorDrawable(Color.argb(95, 0, 0, 0)))
            scaleType = ImageView.ScaleType.FIT_XY
            visibility = View.GONE
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        root.addView(bgView, FrameLayout.LayoutParams(match, match))
        root.addView(dimView, FrameLayout.LayoutParams(match, match))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        content.addView(buildToolbar())
        keysHost = FrameLayout(this)
        content.addView(keysHost, LinearLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(content, FrameLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT))

        settingsPanel = buildSettings()
        root.addView(settingsPanel, FrameLayout.LayoutParams(match, match))

        reloadBackground()
        buildKeys()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!::root.isInitialized) return
        val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        mode = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0
        showEmoji = false
        caps = false
        settingsPanel.visibility = View.GONE
        val f = File(filesDir, "bg.jpg")
        val stamp = if (f.exists()) f.lastModified() else -1L
        if (stamp != bgStamp) reloadBackground()
        buildKeys()
        updateAutoShift()
    }

    fun reloadBackground() {
        if (!::bgView.isInitialized) return
        val f = File(filesDir, "bg.jpg")
        if (f.exists()) {
            try {
                val bmp = BitmapFactory.decodeFile(f.path)
                if (bmp != null) {
                    bgView.setImageBitmap(bmp)
                    dimView.visibility = View.VISIBLE
                    bgStamp = f.lastModified()
                    return
                }
            } catch (e: Throwable) {
            }
        }
        bgView.setImageDrawable(null)
        dimView.visibility = View.GONE
        bgStamp = -1L
    }

    private fun glass(pressed: Boolean): Drawable {
        val r = dp(14).toFloat()
        val fill = (alphaPct() * 2.3f).toInt().coerceIn(0, 235)
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(Color.argb(if (pressed) minOf(255, fill + 70) else fill, 38, 38, 40))
            setStroke(dp(1), Color.argb(if (pressed) 235 else 150, 214, 214, 220))
        }
        val hpx = dp(heightDp())
        val gloss = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.argb(if (pressed) 110 else 70, 255, 255, 255), Color.argb(0, 255, 255, 255))
        ).apply { cornerRadius = r - dp(2) }
        val glow = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(Color.argb(34, 255, 255, 255), Color.argb(0, 255, 255, 255))
        ).apply { cornerRadius = r - dp(2) }
        return LayerDrawable(arrayOf<Drawable>(base, gloss, glow)).apply {
            setLayerInset(1, dp(2), dp(2), dp(2), (hpx * 0.5f).toInt())
            setLayerInset(2, dp(3), (hpx * 0.62f).toInt(), dp(3), dp(2))
        }
    }

    @Suppress("DEPRECATION")
    private fun haptic() {
        if (!prefs.getBoolean("vib", true)) return
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(14, 90))
        } else {
            v.vibrate(14)
        }
    }

    private fun startRepeat(a: () -> Unit) {
        stopRepeat()
        val r = object : Runnable {
            override fun run() {
                a()
                handler.postDelayed(this, 45)
            }
        }
        repeater = r
        handler.postDelayed(r, 380)
    }

    private fun stopRepeat() {
        repeater?.let { handler.removeCallbacks(it) }
        repeater = null
    }

    private fun key(label: String?, iconRes: Int?, weight: Float, repeat: Boolean = false, action: () -> Unit): KeyView {
        val k = KeyView(this)
        k.gravity = Gravity.CENTER
        k.setTextColor(Color.WHITE)
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        k.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        k.includeFontPadding = false
        k.setPadding(0, 0, 0, 0)
        if (label != null) k.text = label
        if (iconRes != null) {
            k.icon = getDrawable(iconRes)
            k.iconSize = dp(24)
        }
        k.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
            setMargins(dp(3), dp(4), dp(3), dp(4))
        }
        k.background = glass(false)
        k.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = glass(true)
                    haptic()
                    action()
                    if (repeat) startRepeat(action)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = glass(false)
                    stopRepeat()
                }
            }
            true
        }
        keyViews.add(k)
        return k
    }

    private fun newRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp()) + dp(8))
        setPadding(dp(3), 0, dp(3), 0)
        rowViews.add(this)
    }

    private fun spacer(w: Float): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(0, 1, w)
    }

    private fun chars(s: String): List<String> = s.map { it.toString() }

    private fun buildToolbar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
            setPadding(dp(8), dp(2), dp(8), 0)
        }
        fun tool(icon: Int, desc: String, action: () -> Unit) {
            val iv = ImageView(this)
            iv.setImageResource(icon)
            iv.contentDescription = desc
            iv.setPadding(dp(11), dp(9), dp(11), dp(9))
            iv.scaleType = ImageView.ScaleType.FIT_CENTER
            iv.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.alpha = 0.45f
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.alpha = 1f
                }
                false
            }
            iv.setOnClickListener { haptic(); action() }
            bar.addView(iv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        tool(R.drawable.ic_clipboard, "Вставить из буфера") { pasteClipboard() }
        tool(R.drawable.ic_settings, "Настройки") { settingsPanel.visibility = View.VISIBLE }
        tool(R.drawable.ic_emoji, "Смайлы") { showEmoji = !showEmoji; buildKeys() }
        tool(R.drawable.ic_translate, "Язык") { nextLang() }
        tool(R.drawable.ic_mic, "Голосовой ввод") { startVoice() }
        return bar
    }

    private fun pasteClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString() else null
        if (text.isNullOrEmpty()) toast("Буфер пуст") else commit(text)
    }

    private fun nextLang() {
        lang = (lang + 1) % langs.size
        mode = 0
        shift = false
        caps = false
        showEmoji = false
        buildKeys()
        updateAutoShift()
        toast(langs[lang])
    }

    private fun startVoice() {
        try {
            val i = Intent(this, VoiceActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("lang", langCodes[lang])
            startActivity(i)
        } catch (e: Exception) {
            toast("Голосовой ввод недоступен")
        }
    }

    @Suppress("DEPRECATION")
    private fun switchIme() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val token = window?.window?.attributes?.token
        val ok = token != null && imm.switchToNextInputMethod(token, false)
        if (!ok) imm.showInputMethodPicker()
    }

    fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
        updateAutoShift()
    }

    private fun backspace() {
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateAutoShift()
    }

    private fun enter() {
        val ei = currentInputEditorInfo
        val opts = ei?.imeOptions ?: 0
        val act = opts and EditorInfo.IME_MASK_ACTION
        val noAction = (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val ic = currentInputConnection ?: return
        if (!noAction && act != EditorInfo.IME_ACTION_NONE && act != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(act)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
        updateAutoShift()
    }

    private fun updateAutoShift() {
        if (caps || mode != 0 || showEmoji) return
        val ei = currentInputEditorInfo ?: return
        val ic = currentInputConnection ?: return
        if (ei.inputType == 0) return
        shift = ic.getCursorCapsMode(ei.inputType) != 0
        refreshShift()
    }

    private fun refreshShift() {
        shiftKey?.let {
            it.icon = getDrawable(if (shift || caps) R.drawable.ic_shift_on else R.drawable.ic_shift)
            it.invalidate()
        }
    }

    private fun onShift() {
        val now = System.currentTimeMillis()
        if (now - lastShift < 350) {
            caps = true
            shift = true
        } else if (caps) {
            caps = false
            shift = false
        } else {
            shift = !shift
        }
        lastShift = now
        refreshShift()
    }

    private fun typeChar(label: String) {
        val out = if (mode == 0 && (shift || caps)) label.uppercase() else label
        if (mode == 0 && shift && !caps) {
            shift = false
            refreshShift()
        }
        commit(out)
    }

    private fun addChar(row: LinearLayout, label: String, weight: Float) {
        row.addView(key(if (mode == 0) label.uppercase() else label, null, weight) { typeChar(label) })
    }

    private fun buildKeys() {
        keysHost.removeAllViews()
        keyViews.clear()
        rowViews.clear()
        shiftKey = null
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (showEmoji) buildEmoji(col) else buildLetters(col)
        keysHost.addView(
            col,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun buildLetters(col: LinearLayout) {
        val punct = listOf(".", ",", "?", "!", "'")
        val rows: List<List<String>> = when (mode) {
            1 -> listOf(chars("1234567890"), listOf("-", "/", ":", ";", "(", ")", "₴", "&", "@", "\""), punct)
            2 -> listOf(chars("[]{}#%^*+="), listOf("_", "\\", "|", "~", "<", ">", "€", "£", "$", "•"), punct)
            else -> when (lang) {
                0 -> listOf(chars("qwertyuiop"), chars("asdfghjkl"), chars("zxcvbnm"))
                1 -> listOf(chars("йцукенгшщзхъ"), chars("фывапролджэ"), chars("ячсмитьбю"))
                else -> listOf(chars("йцукенгшщзхї"), chars("фівапролджє"), chars("ячсмитьбюґ"))
            }
        }

        val r1 = newRow()
        rows[0].forEach { addChar(r1, it, 1f) }
        col.addView(r1)

        val r2 = newRow()
        if (mode == 0) r2.addView(spacer(0.5f))
        rows[1].forEach { addChar(r2, it, 1f) }
        if (mode == 0) r2.addView(spacer(0.5f))
        col.addView(r2)

        val r3 = newRow()
        if (mode == 0) {
            val edge = (rows[0].size - rows[2].size) / 2f
            val sk = key(null, if (shift || caps) R.drawable.ic_shift_on else R.drawable.ic_shift, edge) { onShift() }
            shiftKey = sk
            r3.addView(sk)
            rows[2].forEach { addChar(r3, it, 1f) }
            r3.addView(key(null, R.drawable.ic_backspace, edge, true) { backspace() })
        } else {
            r3.addView(key(if (mode == 1) "#+=" else "123", null, 1.5f) {
                mode = if (mode == 1) 2 else 1
                buildKeys()
            })
            rows[2].forEach { addChar(r3, it, 1.4f) }
            r3.addView(key(null, R.drawable.ic_backspace, 1.5f, true) { backspace() })
        }
        col.addView(r3)

        val r4 = newRow()
        r4.addView(key(if (mode == 0) "123" else "ABC", null, 1.5f) {
            mode = if (mode == 0) 1 else 0
            buildKeys()
            updateAutoShift()
        })
        r4.addView(key(null, R.drawable.ic_globe, 1.3f) { switchIme() })
        r4.addView(key(null, null, 5f) { commit(" ") })
        r4.addView(key(".", null, 1.2f) { commit(".") })
        r4.addView(key(null, R.drawable.ic_enter, 1.5f) { enter() })
        col.addView(r4)
    }

    private fun buildEmoji(col: LinearLayout) {
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
            setPadding(dp(8), 0, dp(8), 0)
        }
        emojiTabs.forEachIndexed { i, e ->
            val t = TextView(this).apply {
                text = e
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                alpha = if (i == emojiCat) 1f else 0.45f
                setOnClickListener { haptic(); emojiCat = i; buildKeys() }
            }
            tabs.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        col.addView(tabs)

        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        emojiSets[emojiCat].split(" ").chunked(8).forEach { line ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46))
                setPadding(dp(6), 0, dp(6), 0)
            }
            for (j in 0 until 8) {
                val e = line.getOrNull(j)
                val tv = TextView(this).apply {
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                    if (e != null) {
                        text = e
                        setOnClickListener { haptic(); commit(e) }
                    }
                }
                row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
            list.addView(row)
        }
        sv.addView(list)
        col.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (dp(heightDp() + 8)) * 3 - dp(40)))

        val b = newRow()
        b.addView(key("ABC", null, 1.5f) { showEmoji = false; buildKeys(); updateAutoShift() })
        b.addView(key(null, null, 5f) { commit(" ") })
        b.addView(key(null, R.drawable.ic_backspace, 1.5f, true) { backspace() })
        b.addView(key(null, R.drawable.ic_enter, 1.5f) { enter() })
        col.addView(b)
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.argb(220, 255, 255, 255))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setPadding(0, dp(10), 0, dp(2))
    }

    private fun pill(text: String, action: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(9), dp(14), dp(9))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(Color.argb(46, 255, 255, 255))
            setStroke(dp(1), Color.argb(120, 255, 255, 255))
        }
        setOnClickListener { haptic(); action() }
    }

    private fun seek(max: Int, progress: Int, onChange: (Int) -> Unit): SeekBar = SeekBar(this).apply {
        this.max = max
        this.progress = progress
        progressTintList = ColorStateList.valueOf(Color.WHITE)
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(p)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }

    private fun buildSettings(): ScrollView {
        val sv = ScrollView(this).apply {
            setBackgroundColor(Color.argb(242, 14, 14, 16))
            visibility = View.GONE
            isClickable = true
        }
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(12))
        }

        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply {
            text = "Настройки"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding(dp(14), dp(8), dp(4), dp(8))
            setOnClickListener { settingsPanel.visibility = View.GONE }
        })
        c.addView(head)

        c.addView(label("Фон клавиатуры"))
        val bgRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bgRow.addView(pill("Выбрать фото") {
            try {
                startActivity(Intent(this, ImagePickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                toast("Не удалось открыть галерею")
            }
        })
        bgRow.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
        bgRow.addView(pill("Сбросить фон") {
            File(filesDir, "bg.jpg").delete()
            reloadBackground()
        })
        c.addView(bgRow)

        c.addView(label("Прозрачность кнопок"))
        c.addView(seek(100, alphaPct()) { p ->
            prefs.edit().putInt("alpha", p).apply()
            keyViews.forEach { it.background = glass(false) }
        })

        c.addView(label("Высота кнопок"))
        c.addView(seek(28, heightDp() - 36) { p ->
            prefs.edit().putInt("height", 36 + p).apply()
            buildKeys()
        })

        val vibRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        vibRow.addView(TextView(this).apply {
            text = "Вибрация при нажатии"
            setTextColor(Color.argb(220, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        vibRow.addView(Switch(this).apply {
            isChecked = prefs.getBoolean("vib", true)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            trackTintList = ColorStateList.valueOf(Color.argb(120, 255, 255, 255))
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("vib", on).apply() }
        })
        c.addView(vibRow)

        sv.addView(c)
        return sv
    }
}
