package com.example.overlay

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.MainActivity
import com.example.data.DisplayMode
import com.example.data.SourceScript
import com.example.data.TranslatedBlock
import com.example.data.TranslationResult
import kotlin.math.abs

class FloatingOverlayController(
  private val context: Context,
  private val onCaptureRequested: () -> Unit,
  private val onModeChanged: (DisplayMode) -> Unit,
  private val onScriptChanged: (SourceScript) -> Unit,
  private val onStopRequested: () -> Unit,
) {
  private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val metrics get() = context.resources.displayMetrics
  private fun dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), metrics).toInt()

  private var bubbleView: View? = null
  private var bubbleParams: WindowManager.LayoutParams? = null
  private var statusView: View? = null
  private var resultOverlayView: View? = null
  private var miniMenuView: View? = null
  private var blockDetailView: View? = null

  private var currentMode: DisplayMode = DisplayMode.IN_PLACE
  private var currentScript: SourceScript = SourceScript.LATIN
  private var lastResult: TranslationResult? = null

  private val overlayWindowType: Int
    get() =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }

  fun updatePreferences(mode: DisplayMode, script: SourceScript) {
    currentMode = mode
    currentScript = script
  }

  @SuppressLint("ClickableViewAccessibility")
  fun showBubble() {
    if (bubbleView != null) return
    val sizePx = dp(56)
    val root =
      FrameLayout(context).apply {
        contentDescription = "Tombol melayang LayarAI"
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_PRIMARY)
            setStroke(dp(2), Color.WHITE)
          }
        elevation = dp(8).toFloat()
      }

    val glyph =
      TextView(context).apply {
        text = "AI"
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        gravity = Gravity.CENTER
      }
    root.addView(
      glyph,
      FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      ),
    )

    val params =
      WindowManager.LayoutParams(
          sizePx,
          sizePx,
          overlayWindowType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
          PixelFormat.TRANSLUCENT,
        )
        .apply {
          gravity = Gravity.TOP or Gravity.START
          x = metrics.widthPixels - sizePx - dp(16)
          y = metrics.heightPixels / 3
        }

    var startX = 0
    var startY = 0
    var touchStartX = 0f
    var touchStartY = 0f
    var moved = false

    root.setOnTouchListener { _, event ->
      when (event.action) {
        MotionEvent.ACTION_DOWN -> {
          startX = params.x
          startY = params.y
          touchStartX = event.rawX
          touchStartY = event.rawY
          moved = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = (event.rawX - touchStartX).toInt()
          val dy = (event.rawY - touchStartY).toInt()
          if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
          params.x = (startX + dx).coerceIn(0, metrics.widthPixels - sizePx)
          params.y = (startY + dy).coerceIn(dp(24), metrics.heightPixels - sizePx - dp(48))
          runCatching { windowManager.updateViewLayout(root, params) }
          true
        }
        MotionEvent.ACTION_UP -> {
          if (!moved) {
            if (resultOverlayView != null) {
              clearResultOverlay()
            } else {
              onCaptureRequested()
            }
          }
          true
        }
        else -> false
      }
    }

    root.setOnLongClickListener {
      toggleMiniMenu()
      true
    }

    runCatching {
      windowManager.addView(root, params)
      bubbleView = root
      bubbleParams = params
    }
  }

  fun setAllOverlaysHiddenForCapture(hidden: Boolean) {
    val visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    bubbleView?.visibility = visibility
    miniMenuView?.visibility = if (hidden) View.GONE else View.VISIBLE
    statusView?.visibility = if (hidden) View.GONE else View.VISIBLE
    resultOverlayView?.visibility = if (hidden) View.GONE else View.VISIBLE
    blockDetailView?.visibility = if (hidden) View.GONE else View.VISIBLE
  }

  fun showBusy(message: String) {
    hideStatus()
    clearResultOverlay()
    val container =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(12), dp(18), dp(12))
        background =
          GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(COLOR_DARK_CARD)
            setStroke(dp(1), COLOR_PRIMARY_LIGHT)
          }
        elevation = dp(10).toFloat()
      }
    val spinner =
      ProgressBar(context).apply {
        isIndeterminate = true
      }
    container.addView(spinner, LinearLayout.LayoutParams(dp(20), dp(20)))
    val text =
      TextView(context).apply {
        this.text = message
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(dp(12), 0, 0, 0)
      }
    container.addView(text)

    val params =
      WindowManager.LayoutParams(
          WindowManager.LayoutParams.WRAP_CONTENT,
          WindowManager.LayoutParams.WRAP_CONTENT,
          overlayWindowType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
          PixelFormat.TRANSLUCENT,
        )
        .apply {
          gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
          y = dp(64)
        }
    runCatching {
      windowManager.addView(container, params)
      statusView = container
    }
  }

  fun hideStatus() {
    statusView?.let { runCatching { windowManager.removeView(it) } }
    statusView = null
  }

  fun showResult(result: TranslationResult, mode: DisplayMode) {
    hideStatus()
    hideMiniMenu()
    clearResultOverlay()
    lastResult = result
    currentMode = mode
    when (mode) {
      DisplayMode.IN_PLACE -> showInPlaceOverlay(result)
      DisplayMode.FLOATING_CARD -> showFloatingCard(result)
    }
  }

  private fun showInPlaceOverlay(result: TranslationResult) {
    val root =
      FrameLayout(context).apply {
        setBackgroundColor(Color.parseColor("#2A000000"))
      }

    val screenW = metrics.widthPixels
    val screenH = metrics.heightPixels

    result.blocks.forEach { block ->
      val leftPx = (block.box.left * screenW).toInt().coerceIn(dp(6), screenW - dp(80))
      val topPx = (block.box.top * screenH).toInt().coerceIn(dp(36), screenH - dp(90))
      val widthPx = (block.box.width * screenW).toInt().coerceIn(dp(72), screenW - leftPx - dp(6))
      val minHeightPx = (block.box.height * screenH).toInt().coerceAtLeast(dp(32))

      val bgColor = if (block.darkBackgroundHint) COLOR_SCRIM_DARK else COLOR_SCRIM_LIGHT
      val fgColor = if (block.darkBackgroundHint) Color.WHITE else COLOR_TEXT_DARK

      val pill =
        TextView(context).apply {
          text = block.translatedText
          setTextColor(fgColor)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
          setLineSpacing(dp(2).toFloat(), 1f)
          setPadding(dp(8), dp(5), dp(8), dp(5))
          textDirection = if (block.isRtl) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
          maxLines = 8
          ellipsize = TextUtils.TruncateAt.END
          background =
            GradientDrawable().apply {
              cornerRadius = dp(8).toFloat()
              setColor(bgColor)
              setStroke(dp(1), Color.parseColor("#555FD0CC"))
            }
          setOnClickListener { showBlockDetailDialog(block) }
        }

      val lp =
        FrameLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
          leftMargin = leftPx
          topMargin = topPx
        }
      pill.minimumHeight = minHeightPx.coerceAtMost(dp(140))
      root.addView(pill, lp)
    }

    // Bottom floating toolbar for quick mode switching, copy, and dismiss
    val toolbar = buildResultToolbar(result)
    val toolbarLp =
      FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        .apply {
          gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
          bottomMargin = dp(32)
        }
    root.addView(toolbar, toolbarLp)

    val params =
      WindowManager.LayoutParams(
          WindowManager.LayoutParams.MATCH_PARENT,
          WindowManager.LayoutParams.MATCH_PARENT,
          overlayWindowType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
          PixelFormat.TRANSLUCENT,
        )
    runCatching {
      windowManager.addView(root, params)
      resultOverlayView = root
    }
  }

  private fun showFloatingCard(result: TranslationResult) {
    val cardWidth = (metrics.widthPixels * 0.92f).toInt()
    val maxCardHeight = (metrics.heightPixels * 0.56f).toInt()

    val root =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(12))
        background =
          GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(COLOR_DARK_CARD)
            setStroke(dp(1), Color.parseColor("#445FD0CC"))
          }
        elevation = dp(12).toFloat()
      }

    // Header row
    val header =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }
    val title =
      TextView(context).apply {
        text = "LayarAI · ${result.sourceScript.shortLabel} → ${result.targetLanguage}"
        setTextColor(COLOR_PRIMARY_LIGHT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
      }
    header.addView(title)

    val closeBtn =
      createChipButton("Tutup", COLOR_SURFACE_DARK) { clearResultOverlay() }
    header.addView(closeBtn)
    root.addView(header)

    val meta =
      TextView(context).apply {
        val engine = if (result.usedVisionOcr) "Vision OCR" else "ML Kit OCR"
        text = "$engine · ${result.modelUsed} · ${result.blocks.size} blok"
        setTextColor(Color.parseColor("#B7CAC7"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setPadding(0, dp(2), 0, dp(8))
      }
    root.addView(meta)

    val scroll = ScrollView(context)
    val content =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
      }

    if (result.summary.isNotBlank()) {
      val summaryBox =
        TextView(context).apply {
          text = result.summary
          setTextColor(Color.WHITE)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
          setLineSpacing(dp(3).toFloat(), 1f)
          setPadding(dp(12), dp(10), dp(12), dp(10))
          background =
            GradientDrawable().apply {
              cornerRadius = dp(12).toFloat()
              setColor(Color.parseColor("#233434"))
            }
        }
      content.addView(
        summaryBox,
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
          )
          .apply { bottomMargin = dp(10) },
      )
    }

    result.blocks.forEach { block ->
      val item =
        LinearLayout(context).apply {
          orientation = LinearLayout.VERTICAL
          setPadding(dp(10), dp(8), dp(10), dp(8))
          background =
            GradientDrawable().apply {
              cornerRadius = dp(10).toFloat()
              setColor(Color.parseColor("#182525"))
            }
          setOnClickListener { showBlockDetailDialog(block) }
        }
      val orig =
        TextView(context).apply {
          text = block.originalText
          setTextColor(Color.parseColor("#9EB5B2"))
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
          textDirection = if (block.isRtl) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
          maxLines = 3
          ellipsize = TextUtils.TruncateAt.END
        }
      val trans =
        TextView(context).apply {
          text = block.translatedText
          setTextColor(Color.WHITE)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
          setPadding(0, dp(3), 0, 0)
        }
      item.addView(orig)
      item.addView(trans)
      content.addView(
        item,
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
          )
          .apply { bottomMargin = dp(6) },
      )
    }

    scroll.addView(content)
    root.addView(
      scroll,
      LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        maxCardHeight.coerceAtMost(dp(340)),
      ),
    )

    val actions = buildResultToolbar(result)
    root.addView(
      actions,
      LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        .apply {
          gravity = Gravity.CENTER_HORIZONTAL
          topMargin = dp(10)
        },
    )

    val params =
      WindowManager.LayoutParams(
          cardWidth,
          WindowManager.LayoutParams.WRAP_CONTENT,
          overlayWindowType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
          PixelFormat.TRANSLUCENT,
        )
        .apply {
          gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
          y = dp(32)
        }
    runCatching {
      windowManager.addView(root, params)
      resultOverlayView = root
    }
  }

  private fun buildResultToolbar(result: TranslationResult): LinearLayout {
    val bar =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(6), dp(8), dp(6))
        background =
          GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(COLOR_DARK_CARD)
            setStroke(dp(1), COLOR_PRIMARY_LIGHT)
          }
        elevation = dp(10).toFloat()
      }

    val nextMode =
      if (currentMode == DisplayMode.IN_PLACE) DisplayMode.FLOATING_CARD else DisplayMode.IN_PLACE
    val switchLabel =
      if (nextMode == DisplayMode.FLOATING_CARD) "Mode Kartu" else "Mode In-Place"
    bar.addView(
      createChipButton(switchLabel, COLOR_PRIMARY) {
        onModeChanged(nextMode)
        showResult(result, nextMode)
      }
    )
    bar.addView(spacer(dp(6)))
    bar.addView(
      createChipButton("Salin", COLOR_SURFACE_DARK) {
        copyToClipboard(result.translatedTextCombined)
      }
    )
    bar.addView(spacer(dp(6)))
    bar.addView(
      createChipButton("Tutup", COLOR_AMBER) { clearResultOverlay() }
    )
    return bar
  }

  private fun showBlockDetailDialog(block: TranslatedBlock) {
    hideBlockDetail()
    val card =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background =
          GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(COLOR_DARK_CARD)
            setStroke(dp(1), COLOR_PRIMARY_LIGHT)
          }
        elevation = dp(16).toFloat()
      }

    val labelOrig =
      TextView(context).apply {
        text = "Teks Asli"
        setTextColor(COLOR_PRIMARY_LIGHT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val orig =
      TextView(context).apply {
        text = block.originalText
        setTextColor(Color.parseColor("#CBDAD7"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        textDirection = if (block.isRtl) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
        setPadding(0, dp(2), 0, dp(8))
      }
    val labelTrans =
      TextView(context).apply {
        text = "Terjemahan"
        setTextColor(COLOR_AMBER)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val trans =
      TextView(context).apply {
        text = block.translatedText
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        setPadding(0, dp(2), 0, dp(12))
      }

    val row =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
      }
    row.addView(
      createChipButton("+ Glosarium", COLOR_PRIMARY) {
        hideBlockDetail()
        val intent =
          Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_GLOSSARY_SOURCE, block.originalText.take(60))
            putExtra(MainActivity.EXTRA_GLOSSARY_TARGET, block.translatedText.take(60))
          }
        context.startActivity(intent)
      }
    )
    row.addView(spacer(dp(6)))
    row.addView(
      createChipButton("Salin", COLOR_SURFACE_DARK) {
        copyToClipboard(block.translatedText)
        hideBlockDetail()
      }
    )
    row.addView(spacer(dp(6)))
    row.addView(createChipButton("Tutup", COLOR_SURFACE_DARK) { hideBlockDetail() })

    card.addView(labelOrig)
    card.addView(orig)
    card.addView(labelTrans)
    card.addView(trans)
    card.addView(row)

    val params =
      WindowManager.LayoutParams(
          (metrics.widthPixels * 0.88f).toInt(),
          WindowManager.LayoutParams.WRAP_CONTENT,
          overlayWindowType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
          PixelFormat.TRANSLUCENT,
        )
        .apply { gravity = Gravity.CENTER }
    runCatching {
      windowManager.addView(card, params)
      blockDetailView = card
    }
  }

  private fun toggleMiniMenu() {
    if (miniMenuView != null) {
      hideMiniMenu()
      return
    }
    val menu =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background =
          GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(COLOR_DARK_CARD)
            setStroke(dp(1), Color.parseColor("#555FD0CC"))
          }
        elevation = dp(12).toFloat()
      }
    val title =
      TextView(context).apply {
        text = "Kontrol Cepat LayarAI"
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setPadding(0, 0, 0, dp(8))
      }
    menu.addView(title)

    // Script selector row
    val scriptRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
      }
    SourceScript.entries.forEach { script ->
      val bg = if (script == currentScript) COLOR_PRIMARY else COLOR_SURFACE_DARK
      scriptRow.addView(
        createChipButton(script.sampleGlyph, bg) {
          currentScript = script
          onScriptChanged(script)
          Toast.makeText(context, "Aksara: ${script.label}", Toast.LENGTH_SHORT).show()
          hideMiniMenu()
        }
      )
      scriptRow.addView(spacer(dp(4)))
    }
    menu.addView(scriptRow)
    menu.addView(spacer(dp(8)))

    val modeRow =
      LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
      }
    modeRow.addView(
      createChipButton(
        "In-Place",
        if (currentMode == DisplayMode.IN_PLACE) COLOR_PRIMARY else COLOR_SURFACE_DARK,
      ) {
        currentMode = DisplayMode.IN_PLACE
        onModeChanged(DisplayMode.IN_PLACE)
        lastResult?.let { showResult(it, DisplayMode.IN_PLACE) }
        hideMiniMenu()
      }
    )
    modeRow.addView(spacer(dp(6)))
    modeRow.addView(
      createChipButton(
        "Kartu",
        if (currentMode == DisplayMode.FLOATING_CARD) COLOR_PRIMARY else COLOR_SURFACE_DARK,
      ) {
        currentMode = DisplayMode.FLOATING_CARD
        onModeChanged(DisplayMode.FLOATING_CARD)
        lastResult?.let { showResult(it, DisplayMode.FLOATING_CARD) }
        hideMiniMenu()
      }
    )
    menu.addView(modeRow)
    menu.addView(spacer(dp(8)))

    val bottomRow =
      LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    bottomRow.addView(
      createChipButton("Buka App", COLOR_SURFACE_DARK) {
        hideMiniMenu()
        val intent =
          Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
          }
        context.startActivity(intent)
      }
    )
    bottomRow.addView(spacer(dp(6)))
    bottomRow.addView(
      createChipButton("Hentikan", COLOR_AMBER) {
        hideMiniMenu()
        onStopRequested()
      }
    )
    menu.addView(bottomRow)

    val params =
      WindowManager.LayoutParams(
          WindowManager.LayoutParams.WRAP_CONTENT,
          WindowManager.LayoutParams.WRAP_CONTENT,
          overlayWindowType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
          PixelFormat.TRANSLUCENT,
        )
        .apply {
          gravity = Gravity.CENTER_VERTICAL or Gravity.END
          x = dp(16)
        }
    runCatching {
      windowManager.addView(menu, params)
      miniMenuView = menu
    }
  }

  private fun createChipButton(label: String, bgColor: Int, onClick: () -> Unit): TextView =
    TextView(context).apply {
      text = label
      setTextColor(Color.WHITE)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      gravity = Gravity.CENTER
      minimumHeight = dp(38)
      setPadding(dp(12), dp(8), dp(12), dp(8))
      background =
        GradientDrawable().apply {
          cornerRadius = dp(18).toFloat()
          setColor(bgColor)
        }
      setOnClickListener { onClick() }
    }

  private fun spacer(sizePx: Int): View =
    View(context).apply { layoutParams = LinearLayout.LayoutParams(sizePx, sizePx) }

  private fun copyToClipboard(text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("LayarAI", text))
    Toast.makeText(context, "Terjemahan disalin", Toast.LENGTH_SHORT).show()
  }

  fun hideMiniMenu() {
    miniMenuView?.let { runCatching { windowManager.removeView(it) } }
    miniMenuView = null
  }

  fun hideBlockDetail() {
    blockDetailView?.let { runCatching { windowManager.removeView(it) } }
    blockDetailView = null
  }

  fun clearResultOverlay() {
    hideBlockDetail()
    resultOverlayView?.let { runCatching { windowManager.removeView(it) } }
    resultOverlayView = null
  }

  fun showError(message: String) {
    hideStatus()
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
  }

  fun destroy() {
    hideStatus()
    hideMiniMenu()
    clearResultOverlay()
    bubbleView?.let { runCatching { windowManager.removeView(it) } }
    bubbleView = null
  }

  companion object {
    private val COLOR_PRIMARY = Color.parseColor("#0F6E6E")
    private val COLOR_PRIMARY_LIGHT = Color.parseColor("#5FD0CC")
    private val COLOR_AMBER = Color.parseColor("#E07A3F")
    private val COLOR_DARK_CARD = Color.parseColor("#F0132020")
    private val COLOR_SURFACE_DARK = Color.parseColor("#2A3D3D")
    private val COLOR_SCRIM_DARK = Color.parseColor("#DB0D1818")
    private val COLOR_SCRIM_LIGHT = Color.parseColor("#ECFFFFFF")
    private val COLOR_TEXT_DARK = Color.parseColor("#122020")
  }
}
