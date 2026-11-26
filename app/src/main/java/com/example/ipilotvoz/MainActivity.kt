package com.example.ipilotvoz

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.*
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private val BG = 0xFFF2F4F8.toInt()
    private val CARD = Color.WHITE
    private val INK = 0xFF1B1F2A.toInt()
    private val MUTED = 0xFF6B7280.toInt()
    private val PRIMARY = 0xFF1E6FEB.toInt()
    private val GREEN = 0xFF16A34A.toInt()
    private val RED = 0xFFE5484D.toInt()

    private lateinit var content: LinearLayout
    private lateinit var startBtn: Button
    private lateinit var tStatus: TextView
    private lateinit var tLast: TextView
    private lateinit var tMic: TextView
    private lateinit var tAcc: TextView
    private lateinit var swProp: Switch
    private lateinit var swAnchor: Switch
    private lateinit var fDeg: EditText
    private lateinit var fDot: EditText
    private lateinit var fPkg: EditText
    private val calib = mutableMapOf<Btn, Pair<EditText, EditText>>()
    private var syncing = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, r: Int = 14, stroke: Int = 0) = GradientDrawable().apply {
        cornerRadius = dp(r).toFloat(); setColor(color); if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun label(t: String, size: Float = 15f, color: Int = INK, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun LinearLayout.put(v: View, top: Int = 8) {
        addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }

    private fun card(title: String, sub: String? = null): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(CARD, 20)
            elevation = dp(2).toFloat(); setPadding(dp(18), dp(16), dp(18), dp(18))
        }
        c.addView(label(title, 17f, INK, true))
        if (sub != null) c.addView(label(sub, 13f, MUTED).apply { setPadding(0, dp(2), 0, dp(4)) })
        content.addView(c, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        return c
    }

    private fun paint(b: Button, color: Int, filled: Boolean) {
        b.setTextColor(if (filled) Color.WHITE else color)
        val base = rounded(if (filled) color else Color.TRANSPARENT, 14, if (filled) 0 else color)
        b.background = RippleDrawable(ColorStateList.valueOf(0x33000000), base, null)
    }

    private fun button(t: String, filled: Boolean = true, onClick: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        stateListAnimator = null; minimumHeight = dp(48); minHeight = dp(48)
        paint(this, PRIMARY, filled); setOnClickListener { onClick() }
    }

    private fun field(v: String, num: Boolean = true, h: String? = null) = EditText(this).apply {
        setText(v); hint = h; textSize = 15f; setTextColor(INK); setHintTextColor(MUTED); setSingleLine()
        background = rounded(0xFFF6F7FB.toInt(), 12, 0xFFD5DAE3.toInt())
        setPadding(dp(14), dp(10), dp(14), dp(10))
        if (num) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
    }

    private fun sw(t: String, on: Boolean, l: (Boolean) -> Unit) = Switch(this).apply {
        text = t; textSize = 15f; setTextColor(INK); setPadding(0, dp(8), 0, dp(8))
        val st = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(st, intArrayOf(PRIMARY, 0xFFF3F4F6.toInt()))
        trackTintList = ColorStateList(st, intArrayOf(0x661E6FEB, 0xFFCBD1DB.toInt()))
        isChecked = on
        setOnCheckedChangeListener { _, v -> l(v) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(24), dp(16), dp(24)) }
        content.addView(label("i-Pilot Voz", 30f, INK, true))
        content.addView(label("Controle por voz do motor Minn Kota", 14f, MUTED).apply { setPadding(0, dp(2), 0, dp(18)) })

        // Escuta
        val c1 = card("Escuta por voz")
        tStatus = label("", 20f, INK, true); c1.put(tStatus, 6)
        tLast = label("", 13f, MUTED); c1.put(tLast, 2)
        startBtn = button("Iniciar escuta") { toggleListening() }; c1.put(startBtn, 14)
        c1.put(label("Diga: \"piloto, aumentar velocidade\" • \"piloto, diminuir velocidade\" • \"piloto, âncora\" • " +
            "\"piloto, direita 10\" • \"piloto, esquerda 25 graus\" • \"piloto, ligar hélice\" • \"piloto, desligar hélice\"", 12f, MUTED), 12)

        // Estado do motor
        val c2 = card("Estado do motor", "Informe o estado real para o app não inverter ligado/desligado.")
        swProp = sw("Hélice ligada", false) { v -> if (!syncing) { State.propOn = v; State.changed() } }
        swAnchor = sw("Âncora ativa", false) { v -> if (!syncing) { State.anchorOn = v; State.changed() } }
        c2.put(swProp, 4); c2.put(swAnchor, 0)

        // Permissões
        val c3 = card("Permissões")
        tMic = label("", 14f, INK); tAcc = label("", 14f, INK)
        c3.put(tMic, 6); c3.put(tAcc, 4)
        c3.put(button("Permitir microfone e notificações", false) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"), 1)
        }, 12)
        c3.put(button("Ativar acessibilidade", false) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, 8)

        // Ajustes
        val c4 = card("Ajustes")
        c4.put(sw("Exigir a palavra \"piloto\" antes do comando", Cfg.wake(this)) { Cfg.setWake(this, it) }, 4)
        c4.put(sw("Tocar no botão âncora ao desativá-la (desligue se o i-Pilot já desativa sozinho)", Cfg.tapAnchorOff(this)) { Cfg.setTapAnchorOff(this, it) }, 0)
        c4.put(label("Graus por toque na seta do i-Pilot", 13f, MUTED), 12)
        fDeg = field(Cfg.degPerTap(this).toString()); c4.put(fDeg, 4)
        c4.put(label("Segundos do ponto verde na tela", 13f, MUTED), 12)
        fDot = field(Cfg.dotSec(this).toString()); c4.put(fDot, 4)
        c4.put(label("Palavras do nome do pacote do i-Pilot (separe por vírgula)", 13f, MUTED), 12)
        fPkg = field(Cfg.pkgHints(this).joinToString(","), false); c4.put(fPkg, 4)

        // Calibração
        val c5 = card("Calibração dos botões", "Posição em % da tela (X e Y). \"Testar\" toca 5 s depois: troque para o i-Pilot e veja o ponto verde.")
        Btn.values().forEach { bt ->
            val (x, y) = Cfg.pos(this, bt)
            val ex = field("%.1f".format(x * 100)); val ey = field("%.1f".format(y * 100))
            calib[bt] = ex to ey
            c5.put(label(bt.label, 14f, INK, true), 12)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            row.addView(ex, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
            row.addView(ey, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
            row.addView(button("Testar", false) {
                save()
                Toast.makeText(this, "Troque para o i-Pilot (5 s)", Toast.LENGTH_SHORT).show()
                Handler(Looper.getMainLooper()).postDelayed({ IPilotAccessibilityService.instance?.repeatTap(bt, 1) }, 5000)
            }, LinearLayout.LayoutParams(-2, -2))
            c5.put(row, 4)
        }

        content.addView(button("Salvar configurações") { save(); Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show() },
            LinearLayout.LayoutParams(-1, -2))

        setContentView(ScrollView(this).apply { setBackgroundColor(BG); isFillViewport = true; addView(content) })
    }

    private fun save() {
        Cfg.setDegPerTap(this, fDeg.text.toString().toIntOrNull() ?: 5)
        Cfg.setDotSec(this, fDot.text.toString().toIntOrNull() ?: 5)
        Cfg.setPkgHints(this, fPkg.text.toString())
        calib.forEach { (bt, e) ->
            val x = e.first.text.toString().toFloatOrNull(); val y = e.second.text.toString().toFloatOrNull()
            if (x != null && y != null) Cfg.setPos(this, bt, x / 100f, y / 100f)
        }
    }

    private fun toggleListening() {
        if (State.listening) { stopService(Intent(this, VoiceService::class.java)); return }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"), 1)
            return
        }
        if (IPilotAccessibilityService.instance == null)
            Toast.makeText(this, "Ative a acessibilidade antes de usar", Toast.LENGTH_LONG).show()
        save()
        ContextCompat.startForegroundService(this, Intent(this, VoiceService::class.java))
    }

    private fun refresh() {
        tStatus.text = if (State.listening) "● Ouvindo" else "Parado"
        tStatus.setTextColor(if (State.listening) GREEN else MUTED)
        tLast.text = "Último comando: ${State.last}"
        startBtn.text = if (State.listening) "Parar escuta" else "Iniciar escuta"
        paint(startBtn, if (State.listening) RED else PRIMARY, true)
        syncing = true
        swProp.isChecked = State.propOn == true
        swProp.text = if (State.propOn == null) "Hélice ligada (estado desconhecido)" else "Hélice ligada"
        swAnchor.isChecked = State.anchorOn
        syncing = false
        val micOk = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        tMic.text = if (micOk) "● Microfone: permitido" else "● Microfone: sem permissão"
        tMic.setTextColor(if (micOk) GREEN else RED)
        val accOk = IPilotAccessibilityService.instance != null
        tAcc.text = if (accOk) "● Acessibilidade: ativa" else "● Acessibilidade: desativada"
        tAcc.setTextColor(if (accOk) GREEN else RED)
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) { refresh() }
    override fun onResume() { super.onResume(); State.listener = { refresh() }; refresh() }
    override fun onPause() { save(); State.listener = null; super.onPause() }
}
