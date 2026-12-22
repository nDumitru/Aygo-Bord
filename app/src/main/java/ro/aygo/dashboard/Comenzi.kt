package ro.aygo.dashboard

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout

/**
 * Comenzile care schimba ceva in masina stau toate aici, dupa parola. Parola opreste atingerile din greseala
 * si pe altcineva care foloseste tableta; nu e o protectie impotriva cuiva care desface aplicatia.
 */
object Comenzi {
    private const val PAROLA = "1121"
    private class Comanda(val nume: Int, val explicatie: Int, val intrebare: Int, val buton: Int, val face: ((Boolean) -> Unit) -> Boolean, val bun: Int, val rau: Int)
    private val COMENZI = listOf(Comanda(R.string.sterge_dtc, R.string.srv_sterge_i, R.string.sterge_2, R.string.sterge, { ObdService.sterge(it) }, R.string.sterse, R.string.nesterse))

    fun deschide(c: Context, spune: (String) -> Unit) {
        val e = EditText(c).apply { setSingleLine(); inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD; transformationMethod = android.text.method.PasswordTransformationMethod.getInstance(); imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN }
        val l = LinearLayout(c).apply { setPadding(c.ui(20), 0, c.ui(20), 0); addView(e, LinearLayout.LayoutParams(-1, -2)) }
        AlertDialog.Builder(c).setTitle(R.string.srv).setMessage(R.string.srv_parola).setView(l).setNegativeButton(R.string.nu, null)
            .setPositiveButton(R.string.da) { _, _ -> if (e.text.toString() == PAROLA) lista(c, spune) else spune(c.getString(R.string.srv_gresit)) }.show()
    }
    private fun lista(c: Context, spune: (String) -> Unit) {
        val l = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(c.ui(16), c.ui(10), c.ui(16), 0) }
        val d = AlertDialog.Builder(c).setTitle(R.string.srv).setMessage(R.string.srv_lista).setView(l).setNegativeButton(R.string.nu, null).create()
        for (x in COMENZI) l.addView(LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(c.buton("(i)") { AlertDialog.Builder(c).setTitle(x.nume).setMessage(x.explicatie).setPositiveButton(R.string.da, null).show() }, LinearLayout.LayoutParams(c.ui(80), c.ui(56)).apply { rightMargin = c.ui(10) })
            addView(c.buton(c.getString(x.nume), 0xFF3A1B1E.toInt(), Cul.ROSU, 0xFFFF8A80.toInt()) { d.dismiss(); confirma(c, x, spune) }, LinearLayout.LayoutParams(0, c.ui(56), 1f))
        })
        d.show()
    }
    private fun confirma(c: Context, x: Comanda, spune: (String) -> Unit) {
        if (Live.faza != Faza.ACTIV) { spune(mesajFaza(c)); return }
        if (ObdService.motorPornit()) { spune(c.getString(R.string.opreste_motorul)); return }
        AlertDialog.Builder(c).setTitle(x.nume).setMessage(x.explicatie).setNegativeButton(R.string.nu, null).setPositiveButton(R.string.continua) { _, _ ->
            AlertDialog.Builder(c).setTitle(R.string.sterge_2t).setMessage(x.intrebare).setNegativeButton(R.string.nu, null).setPositiveButton(x.buton) { _, _ ->
                if (!x.face { bun -> spune(c.getString(if (bun) x.bun else x.rau)) }) spune(c.getString(R.string.opreste_motorul))
            }.show()
        }.show()
    }
}
