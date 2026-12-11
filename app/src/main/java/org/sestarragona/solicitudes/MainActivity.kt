package org.sestarragona.solicitudes

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

private val Navy = Color(0xFF102B46)
private val Teal = Color(0xFF16A6A1)
private val Pale = Color(0xFFF3F7FA)
private val slots = listOf("09:00–11:00", "11:00–13:00", "13:00–15:00", "15:00–17:00", "17:00–19:00", "Nocturno")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Teal, background = Pale)) { App() } }
    }
}

data class Booking(val date: String, val slot: String, val status: String, val docs: String)

@Composable fun App() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("profile", 0) }
    fun get(k: String) = prefs.getString(k, "") ?: ""
    var page by remember { mutableStateOf("home") }
    var month by remember { mutableStateOf(Calendar.getInstance().get(Calendar.MONTH)) }
    var year by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var selectedDate by remember { mutableStateOf("") }
    var selectedSlot by remember { mutableStateOf("") }
    var noCard by remember { mutableStateOf(get("card") == "no") }
    var bottle by remember { mutableStateOf(false) }
    var bookings by remember { mutableStateOf(listOf<Booking>()) }
    var error by remember { mutableStateOf("") }

    fun saveProfile() { prefs.edit().putString("card", if (noCard) "no" else "yes").apply() }
    fun makeBooking() {
        try {
            val pdf = createPdf(ctx, mapOf(
                "ape_sol" to (get("surname1") + " " + get("surname2")).trim(), "nom_sol" to get("name"),
                "dni_sol" to get("dni"), "dom_sol" to get("address"), "cp_sol" to get("zip"),
                "loc_sol" to get("city"), "tel_sol" to get("phone"), "email_sol" to get("email"),
                "dia_sol" to selectedDate, "acces" to "opt_terr"
            ), slots.indexOf(selectedSlot))
            val attachments = arrayListOf(pdf)
            if (noCard) attachments.add(createXlsx(ctx, selectedDate, bottle))
            val uris = ArrayList(attachments.map { FileProvider.getUriForFile(ctx, "${ctx.packageName}.provider", it) })
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "application/octet-stream"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_EMAIL, arrayOf("solicitudesbuceo@sestarragona.org"))
                if (get("copy") .isNotBlank()) putExtra(Intent.EXTRA_CC, arrayOf(get("copy")))
                putExtra(Intent.EXTRA_SUBJECT, "Solicitud de inmersión")
                putExtra(Intent.EXTRA_TEXT, if (noCard) "Apreciados compañeros, os adjunto una solicitud de inmersión y los datos de matrícula del vehículo. Saludos cordiales" else "Apreciados compañeros, os adjunto una solicitud de inmersión. Saludos cordiales")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            bookings = bookings + Booking(selectedDate, selectedSlot, "Pendiente de envío", if (noCard) "PDF + Excel" else "PDF")
            prefs.edit().putString("history", bookings.joinToString("\n") { "${it.date}|${it.slot}|${it.status}|${it.docs}" }).apply()
            ctx.startActivity(Intent.createChooser(intent, "Enviar solicitud con…"))
            page = "history"
        } catch (e: Exception) { error = e.message ?: "No se han podido generar los documentos" }
    }

    Surface(Modifier.fillMaxSize(), color = Pale) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            if (page != "home") Text("‹  Inicio", color = Navy, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { page = "home" }.padding(bottom = 14.dp))
            when (page) {
                "home" -> {
                    Spacer(Modifier.height(16.dp))
                    androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(R.drawable.logo), contentDescription = "Logotipo", modifier = Modifier.fillMaxWidth().height(190.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    Spacer(Modifier.height(16.dp)); Text("Solicitudes de inmersión", style = MaterialTheme.typography.headlineMedium, color = Navy, fontWeight = FontWeight.Bold)
                    Text("Gestión de solicitudes de buceo", color = Color.DarkGray)
                    Spacer(Modifier.height(28.dp)); Button(onClick = { page = "calendar" }, modifier = Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("NUEVA RESERVA") }
                    OutlinedButton(onClick = { page = "history" }, modifier = Modifier.fillMaxWidth()) { Text("Historial") }
                    OutlinedButton(onClick = { page = "settings" }, modifier = Modifier.fillMaxWidth()) { Text("Configuración") }
                    Spacer(Modifier.weight(1f)); Text("v1.0", color = Color.Gray, modifier = Modifier.align(Alignment.End))
                }
                "calendar" -> {
                    Text("Selecciona una fecha", style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { if (month == 0) { month = 11; year-- } else month-- }) { Text("‹") }
                        Text(SimpleDateFormat("MMMM yyyy", Locale("es", "ES")).format(Calendar.getInstance().apply { set(year, month, 1) }).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { if (month == 11) { month = 0; year++ } else month++ }) { Text("›") }
                    }
                    val cal = Calendar.getInstance().apply { set(year, month, 1); set(Calendar.DAY_OF_MONTH, 1) }
                    val offset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
                    val count = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp), color = Navy) } }
                    for (week in 0..5) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (d in 0..6) {
                            val day = week * 7 + d - offset + 1
                            Box(Modifier.padding(vertical = 4.dp).size(38.dp).background(if (day > 0 && day <= count && selectedDate == String.format("%02d/%02d/%04d", day, month+1, year)) Teal else Color.Transparent, RoundedCornerShape(20.dp)).clickable(enabled = day in 1..count) { selectedDate = String.format("%02d/%02d/%04d", day, month+1, year) }, contentAlignment = Alignment.Center) { if (day in 1..count) Text("$day", color = if (selectedDate == String.format("%02d/%02d/%04d", day, month+1, year)) Color.White else Navy) }
                        }
                    }
                    Spacer(Modifier.height(10.dp)); Text("La solicitud debe tramitarse con antelación. Los avisos son informativos.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f)); Button(onClick = { page = "slot" }, enabled = selectedDate.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("CONTINUAR") }
                }
                "slot" -> {
                    Text("Selecciona el horario", style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold); Text(selectedDate, color = Color.Gray)
                    slots.forEach { s -> Card(Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { selectedSlot = s }, colors = CardDefaults.cardColors(containerColor = if (selectedSlot == s) Teal.copy(alpha = .14f) else Color.White)) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = selectedSlot == s, onClick = { selectedSlot = s }); Text(s, color = Navy, fontWeight = FontWeight.Medium) } } }
                    Spacer(Modifier.weight(1f)); Button(onClick = { page = "review" }, enabled = selectedSlot.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("REVISAR SOLICITUD") }
                }
                "settings" -> {
                    Text("Configuración", style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold)
                    var card by remember { mutableStateOf(get("card") != "no") }
                    @Composable fun field(key: String, label: String) { var value by remember { mutableStateOf(get(key)) }; OutlinedTextField(value, { value = it; prefs.edit().putString(key, it).apply() }, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    Text("Datos personales", fontWeight = FontWeight.Bold, color = Navy)
                    field("surname1", "Primer apellido"); field("surname2", "Segundo apellido"); field("name", "Nombre"); field("dni", "DNI / NIF"); field("address", "Dirección"); field("zip", "Código postal"); field("city", "Localidad"); field("province", "Provincia"); field("phone", "Teléfono"); field("email", "Email de contacto")
                    Divider(); Text("Acceso al recinto", fontWeight = FontWeight.Bold, color = Navy)
                    Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(card, { card = true; noCard = false; prefs.edit().putString("card", "yes").apply() }); Text("Dispongo de tarjeta") }
                    Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(!card, { card = false; noCard = true; prefs.edit().putString("card", "no").apply() }); Text("No dispongo de tarjeta") }
                    if (!card) { field("plate", "Matrícula del vehículo") }
                    field("copy", "Email para recibir copia"); field("sender", "Cuenta emisora preferida (referencia)")
                    Text("La cuenta emisora se selecciona en el gestor de correo. El envío se confirma manualmente.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { noCard = !card; page = "home" }, modifier = Modifier.fillMaxWidth()) { Text("GUARDAR") }
                }
                "review" -> {
                    Text("Revisar solicitud", style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold)
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) { Column(Modifier.padding(18.dp)) { Text("Fecha", color = Color.Gray); Text(selectedDate, fontWeight = FontWeight.Bold); Spacer(Modifier.height(12.dp)); Text("Horario", color = Color.Gray); Text(selectedSlot, fontWeight = FontWeight.Bold); Spacer(Modifier.height(12.dp)); Text("Destinatario", color = Color.Gray); Text("solicitudesbuceo@sestarragona.org"); Spacer(Modifier.height(12.dp)); Text("Adjuntos", color = Color.Gray); Text(if (noCard) "• Solicitud de inmersión (PDF)\n• Datos de acceso del vehículo (Excel)" else "• Solicitud de inmersión (PDF)") } }
                    if (noCard) Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(bottle, { bottle = it }); Text("Necesita botella") }
                    if (error.isNotBlank()) Text(error, color = Color.Red)
                    Spacer(Modifier.weight(1f)); Button(onClick = { makeBooking() }, modifier = Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("ABRIR GESTOR DE CORREO") }
                    Text("La apertura del gestor no significa que el correo se haya enviado ni que la inmersión esté autorizada.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
                "history" -> {
                    Text("Historial", style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold)
                    val saved = get("history").lines().filter { it.contains("|") }.map { val p=it.split("|"); Booking(p[0],p[1],p.getOrElse(2){"Pendiente"},p.getOrElse(3){"PDF"}) }
                    if (saved.isEmpty() && bookings.isEmpty()) Text("Todavía no hay solicitudes.", color = Color.Gray)
                    LazyColumn { items((bookings + saved).distinctBy { it.date+it.slot }) { b -> Card(Modifier.fillMaxWidth().padding(vertical=5.dp), colors=CardDefaults.cardColors(containerColor=Color.White)) { Column(Modifier.padding(14.dp)) { Text(b.date+" · "+b.slot, color=Navy, fontWeight=FontWeight.Bold); Text(b.docs); Text(b.status, color=Teal) } } } }
                    Text("El estado queda como pendiente hasta que confirmes el envío fuera de la aplicación.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun createPdf(ctx: android.content.Context, values: Map<String,String>, slot: Int): File {
    val dir = File(ctx.cacheDir, "generated").apply { mkdirs() }
    val target = File(dir, "Solicitud_${System.currentTimeMillis()}.pdf")
    ctx.assets.open("solicitud_original.pdf").use { input -> PDDocument.load(input).use { doc ->
        val form = doc.documentCatalog.acroForm
        form?.setNeedAppearances(true)
        values.forEach { (k,v) -> form?.getField(k)?.setValue(v) }
        if (slot in 0..5) form?.getField("cb_hor${slot+1}")?.setValue("Sí")
        doc.save(target)
    } }
    return target
}

private fun createXlsx(ctx: android.content.Context, date: String, bottle: Boolean): File {
    val dir = File(ctx.cacheDir, "generated").apply { mkdirs() }
    val target = File(dir, "Acceso_${System.currentTimeMillis()}.xlsx")
    val values = listOf("dni", "surname1", "surname2", "name", "plate", "phone", "address", "city", "province", "zip").map { ctx.getSharedPreferences("profile",0).getString(it,"") ?: "" } + listOf(date, if (bottle) "Sí" else "No")
    val entries = linkedMapOf<String,ByteArray>()
    ctx.assets.open("acceso_vehiculo_original.xlsx").use { zin -> ZipInputStream(zin).use { z -> while (true) { val e=z.nextEntry ?: break; if (e.name != "xl/worksheets/sheet1.xml") entries[e.name]=z.readBytes() } } }
    val original = ctx.assets.open("acceso_vehiculo_original.xlsx").use { it.readBytes() }
    val sheet = ZipInputStream(ByteArrayInputStream(original)).use { z -> var b:ByteArray?=null; while(true){val e=z.nextEntry?:break; if(e.name=="xl/worksheets/sheet1.xml"){b=z.readBytes();break}}; b!! }
    val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(sheet))
    val data = doc.getElementsByTagNameNS(ns,"sheetData").item(0) as Element
    val old = doc.getElementsByTagNameNS(ns,"row")
    for (i in old.length-1 downTo 0) { val row=old.item(i) as Element; if(row.getAttribute("r")=="3") row.parentNode.removeChild(row) }
    val row = doc.createElementNS(ns,"row"); row.setAttribute("r","3"); row.setAttribute("spans","2:13")
    val cols = listOf("B","C","D","E","F","G","H","I","J","K","L","M")
    cols.zip(values).forEach { (col,value) ->
        val cell=doc.createElementNS(ns,"c"); cell.setAttribute("r",col+"3"); cell.setAttribute("t","inlineStr")
        val isel=doc.createElementNS(ns,"is"); val t=doc.createElementNS(ns,"t"); t.textContent=value; isel.appendChild(t); cell.appendChild(isel); row.appendChild(cell)
    }
    data.appendChild(row)
    val tf=java.io.ByteArrayOutputStream(); javax.xml.transform.TransformerFactory.newInstance().newTransformer().transform(javax.xml.transform.dom.DOMSource(doc),javax.xml.transform.stream.StreamResult(tf))
    ZipOutputStream(FileOutputStream(target)).use { out ->
        ZipInputStream(ByteArrayInputStream(original)).use { zin -> while(true){ val e=zin.nextEntry?:break; out.putNextEntry(ZipEntry(e.name)); if(e.name=="xl/worksheets/sheet1.xml") out.write(tf.toByteArray()) else out.write(zin.readBytes()); out.closeEntry() } }
    }
    return target
}
