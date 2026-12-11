package com.stickered.app.ui.i18n

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.stickered.app.data.AppLanguage
import java.util.Locale

data class TextRule(val pattern: Regex, val replace: (MatchResult) -> String)

/**
 * Tiny runtime translator. Spanish keys are the exact English strings written in the app;
 * dynamic labels are covered by regex rules. English falls back to the original text.
 */
class AppStrings(
    val language: AppLanguage,
    private val translations: Map<String, String> = emptyMap(),
    private val rules: List<TextRule> = emptyList(),
) {

    fun t(raw: String): String {
        if (raw.isEmpty()) return raw
        translations[raw]?.let { return it }
        if (raw != raw.trim()) {
            translations[raw.trim()]?.let { return it }
        }
        val imagePrefix = "Could not open that image: "
        if (language == AppLanguage.ES_AR && raw.startsWith(imagePrefix)) {
            return "No se pudo abrir esa imagen: " + t(raw.removePrefix(imagePrefix))
        }
        if (raw.startsWith("\u2022 ")) return "\u2022 " + t(raw.substring(2))
        for (rule in rules) {
            val match = rule.pattern.matchEntire(raw) ?: continue
            return rule.replace(match)
        }
        if (raw.contains(" \u00b7 ")) {
            return raw.split(" \u00b7 ").joinToString(" \u00b7 ") { part -> t(part) }
        }
        return raw
    }

    fun t(raw: String, vararg args: Any): String {
        if (args.isEmpty()) return t(raw)
        val template = translations[raw] ?: raw
        return runCatching { String.format(Locale.ROOT, template, *args) }.getOrDefault(template)
    }

    fun plural(count: Int, singular: String, plural: String): String =
        t(if (count == 1) singular else plural, count)
}

val LocalStrings = staticCompositionLocalOf { SpanishStrings }

fun stringsFor(language: AppLanguage): AppStrings =
    if (language == AppLanguage.EN) EnglishStrings else SpanishStrings

private fun rule(pattern: String, block: (MatchResult) -> String) = TextRule(Regex(pattern), block)

private fun match(m: MatchResult, index: Int): String = m.groupValues[index]

private val esArRules = listOf(
    rule("^(\\d+) more$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "falta 1" else "faltan $count"
    },
    rule("^(\\d+) packs?$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 pack" else "$count packs"
    },
    rule("^(\\d+) stickers$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 sticker" else "$count stickers"
    },
    rule("^(\\d+) total$") { "${match(it, 1)} en total" },
    rule("^Photo (\\d+) of (\\d+)$") { "Foto ${match(it, 1)} de ${match(it, 2)}" },
    rule("^Opening photo (\\d+) of (\\d+)$") { "Abriendo foto ${match(it, 1)} de ${match(it, 2)}" },
    rule("^(\\d+) saved$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 guardada" else "$count guardadas"
    },
    rule("^(\\d+) skipped$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 salteada" else "$count salteadas"
    },
    rule("^(\\d+) blocker\\(s\\)$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 bloqueante" else "$count bloqueantes"
    },
    rule("^Fix (\\d+) issues? before sending$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Corregí 1 problema antes de enviar" else "Corregí $count problemas antes de enviar"
    },
    rule("^(\\d+) shared items? waiting$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 elemento compartido esperando" else "$count elementos compartidos esperando"
    },
    rule("^(\\d+) of (\\d+)$") { "${match(it, 1)} de ${match(it, 2)}" },
    rule("^Add (\\d+) more sticker\\(s\\) - WhatsApp needs at least (\\d+)$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) {
            "Falta 1 sticker para llegar a ${match(n, 2)}"
        } else {
            "Faltan $count stickers para llegar a ${match(n, 2)}"
        }
    },
    rule("^Only (\\d+) more sticker\\(s\\) fit in this pack$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Solo entra 1 sticker más en este pack" else "Solo entran $count stickers más en este pack"
    },
    rule("^Must be 512 x 512 \\(is (\\d+) x (\\d+)\\)$") {
        "Debe ser 512 x 512 (es ${match(it, 1)} x ${match(it, 2)})"
    },
    rule("^Stickers must be 512 x 512 \\(got (\\d+) x (\\d+)\\)$") {
        "Los stickers deben ser de 512 x 512 (llegó ${match(it, 1)} x ${match(it, 2)})"
    },
    rule("^Alt text is longer than (\\d+) characters$") {
        "El texto de accesibilidad supera los ${match(it, 1)} caracteres"
    },
    rule("^Up to (\\d+) characters\\. Used by screen readers in WhatsApp\\.$") {
        "Hasta ${match(it, 1)} caracteres. Los usan los lectores de pantalla de WhatsApp."
    },
    rule("^Brush (\\d+)px$") { "Pincel ${match(it, 1)}px" },
    rule("^Image (\\d+)$") { "Imagen ${match(it, 1)}" },
    rule("^Text (\\d+)$") { "Texto ${match(it, 1)}" },
    rule("^Stickers \\((\\d+)/30\\)$") { "Stickers (${match(it, 1)}/30)" },
    rule("^(\\d+) × (\\d+) \\(24–512 allowed\\)$") {
        "${match(it, 1)} × ${match(it, 2)} (se permiten 24–512)"
    },
    rule("^Import (\\d+) photos?$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Importar 1 foto" else "Importar $count fotos"
    },
    rule("^Import (\\d+) clips?$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Importar 1 clip" else "Importar $count clips"
    },
    rule("^Added (\\d+) stickers?$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Se agregó 1 sticker" else "Se agregaron $count stickers"
    },
    rule("^Added (\\d+), skipped (\\d+)$") {
        "Se agregaron ${match(it, 1)} y se saltearon ${match(it, 2)}"
    },
    rule("^(\\d+) added, (\\d+) skipped: (.+)$") {
        "Se agregaron ${match(it, 1)}, se saltearon ${match(it, 2)}: ${match(it, 3)}"
    },
    rule("^(\\d+) added, (\\d+) skipped$") {
        "Se agregaron ${match(it, 1)}, se saltearon ${match(it, 2)}"
    },
    rule("^(\\d+) imported, (\\d+) failed$") {
        "Se importaron ${match(it, 1)}, fallaron ${match(it, 2)}"
    },
    rule("^(\\d+) copies? added$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Se agregó 1 copia" else "Se agregaron $count copias"
    },
    rule("^(\\d+) frames$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 cuadro" else "$count cuadros"
    },
    rule("^(\\d+) sampled frames$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 cuadro de muestra" else "$count cuadros de muestra"
    },
    rule("^(\\d+) preview frames$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 cuadro de vista previa" else "$count cuadros de vista previa"
    },
    rule("^(\\d+) fps · quality (\\d+) · pass (\\d+)$") {
        "${match(it, 1)} fps · calidad ${match(it, 2)} · paso ${match(it, 3)}"
    },
    rule("^Pass (\\d+)/(\\d+) · (\\d+) fps · frame (\\d+)/(\\d+)$") {
        "Paso ${match(it, 1)}/${match(it, 2)} · ${match(it, 3)} fps · cuadro ${match(it, 4)}/${match(it, 5)}"
    },
    rule("^Reading frame (\\d+)/(\\d+)$") { "Leyendo cuadro ${match(it, 1)}/${match(it, 2)}" },
    rule("^(\\d+) selected$") { "${match(it, 1)} seleccionados" },
    rule("^Over (.+) - quality drops automatically on save$") {
        "Supera ${match(it, 1)}: la calidad baja automáticamente al guardar"
    },
    rule("^This removes (\\d+) sticker\\(s\\) from this device\\. If it was added to WhatsApp, it will stop working\\.$") { n ->
        val count = match(n, 1).toInt()
        "Esto borra $count ${if (count == 1) "sticker" else "stickers"} de este dispositivo. Si estaba en WhatsApp, va a dejar de funcionar."
    },
    rule("^Both WhatsApp apps are installed\\. Pick the one that should receive “(.+)”\\.$") {
        "Las dos apps de WhatsApp están instaladas. Elegí cuál debe recibir “${match(it, 1)}”."
    },
    rule("^Delete “(.+)”\\?$") { "¿Eliminar “${match(it, 1)}”?" },
    rule("^Created (.+)$") { "Se creó ${match(it, 1)}" },
    rule("^Added to (.+)$") { "Agregado a ${match(it, 1)}" },
    rule("^Already in (.+)$") { "Ya está en ${match(it, 1)}" },
    rule("^Could not open that image: (.+)$") { "No se pudo abrir esa imagen: ${match(it, 1)}" },
    rule("^This photo and (\\d+) more will be converted with your default look, without opening the editor\\.$") {
        "Esta foto y ${match(it, 1)} más se van a convertir con tu apariencia por defecto, sin abrir el editor."
    },
    rule("^This photo and the (\\d+) remaining photo\\(s\\) will be discarded\\.$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) {
            "Esta foto y la foto restante se van a descartar."
        } else {
            "Esta foto y las $count fotos restantes se van a descartar."
        }
    },
    rule("^max (\\d+) KB$") { "máx. ${match(it, 1)} KB" },
    rule("^(\\d+) seconds$") { "${match(it, 1)} segundos" },
    rule("^(\\d+) static / (\\d+) animated chars$") {
        "${match(it, 1)} estático / ${match(it, 2)} animado"
    },
    rule("^(\\d+) to (\\d+) per sticker$") { "De ${match(it, 1)} a ${match(it, 2)} por sticker" },
    rule("^(\\d+) to (\\d+) stickers$") { "De ${match(it, 1)} a ${match(it, 2)} stickers" },
    rule("^exactly (\\d+) × (\\d+) px$") { "exactamente ${match(it, 1)} × ${match(it, 2)} px" },
    rule("^≤ (\\d+) KB, single frame$") { "≤ ${match(it, 1)} KB, un solo cuadro" },
    rule("^≤ (\\d+) KB, ≤ (\\d+) s, frames ≥ (\\d+) ms$") {
        "≤ ${match(it, 1)} KB, ≤ ${match(it, 2)} s, cuadros ≥ ${match(it, 3)} ms"
    },
    rule("^(\\d+) items? added to your inbox$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Se agregó 1 elemento a tu bandeja" else "Se agregaron $count elementos a tu bandeja"
    },
    rule("^(\\d+) stickers? added$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Se agregó 1 sticker" else "Se agregaron $count stickers"
    },
    rule("^(\\d+) stickers? imported$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "Se importó 1 sticker" else "Se importaron $count stickers"
    },
    rule("^(\\d+) shared items?$") { n ->
        val count = match(n, 1).toInt()
        if (count == 1) "1 elemento compartido" else "$count elementos compartidos"
    },
    rule("^(.+) selected$") { "${match(it, 1)} seleccionado" },
)

private val esArTranslations = mapOf(
    // ---------------- common
    "Back" to "Volver",
    "Cancel" to "Cancelar",
    "Close" to "Cerrar",
    "Close studio" to "Cerrar estudio",
    "Save" to "Guardar",
    "Save & next" to "Guardar y seguir",
    "Delete" to "Eliminar",
    "Delete pack" to "Eliminar pack",
    "Delete sticker" to "Eliminar sticker",
    "Edit" to "Editar",
    "Done" to "Listo",
    "Add" to "Agregar",
    "Add stickers" to "Agregar stickers",
    "Add text" to "Agregar texto",
    "Remove" to "Quitar",
    "More" to "Más",
    "Skip" to "Saltar",
    "Open" to "Abrir",
    "Copy" to "Copiar",
    "See all" to "Ver todo",
    "Try again" to "Reintentar",
    "Discard" to "Descartar",
    "Go back" to "Volver",
    "Settings" to "Ajustes",
    "Import" to "Importar",
    "Clear" to "Vaciar",
    "Clear inbox" to "Vaciar bandeja",
    "Clear temp" to "Limpiar temporales",
    "Full" to "Lleno",
    "Ready" to "Listo",
    "Size" to "Tamaño",
    "File" to "Archivo",
    "File size" to "Tamaño del archivo",
    "Total size" to "Tamaño total",
    "Dimensions" to "Dimensiones",
    "Type" to "Tipo",
    "Color" to "Color",
    "Width" to "Grosor",
    "Offset" to "Desplazamiento",
    "Rotation" to "Rotación",
    "Fill" to "Relleno",
    "Stroke" to "Contorno",
    "Text" to "Texto",
    "Caption" to "Texto",
    "Zoom" to "Zoom",
    "Margin" to "Margen",
    "Rules" to "Reglas",
    "Action" to "Acción",
    "Authority" to "Autoridad",
    "Data version" to "Versión de datos",
    "Last sent" to "Último envío",
    "Canvas" to "Lienzo",
    "Pack size" to "Stickers por pack",
    "Static" to "Estático",
    "Animated" to "Animado",
    "static" to "estático",
    "ANIMATED" to "ANIMADO",
    "STATIC" to "ESTÁTICO",
    "Photos" to "Fotos",
    "Videos & GIFs" to "Videos y GIFs",
    "Working" to "Procesando",
    "Preparing" to "Preparando",
    "Checking pack" to "Verificando pack",
    "Checking pack…" to "Verificando pack…",
    "Encoding animated WebP" to "Codificando WebP animado",
    "Encoding animations" to "Codificando animaciones",
    "Encoding failed" to "La codificación falló",
    "Reading clip…" to "Leyendo el clip…",
    "Building preview…" to "Generando la vista previa…",
    "Finding the subject…" to "Detectando el sujeto…",
    "Receiving share" to "Recibiendo contenido",
    "Opening photo" to "Abriendo foto",
    "Duplicating pack" to "Duplicando pack",
    "Turning photos into stickers" to "Convirtiendo fotos en stickers",
    "No description" to "Sin descripción",
    "Not supported" to "No soportado",
    "File is too large" to "El archivo es demasiado grande",
    "Importing photos" to "Importando fotos",
    "Importing shared media" to "Importando contenido compartido",
    "Unknown" to "Desconocido",
    "Off" to "Apagado",
    "On" to "Encendido",

    // ---------------- home
    "Stick it." to "Pegalo.",
    "Turn photos, videos and questionable screenshots into stickers for your chats." to
        "Convertí fotos, videos y capturas dudosas en stickers para tus chats.",
    "New pack" to "Nuevo pack",
    "Static stickers or animated clips" to "Stickers estáticos o clips animados",
    "Your packs" to "Tus packs",
    "No packs yet" to "Todavía no hay packs",
    "Your first masterpiece is one photo away." to "Tu primera obra maestra está a una foto de distancia.",
    "Create a pack" to "Crear un pack",
    "Create pack" to "Crear pack",
    "Pack name" to "Nombre del pack",
    "Reaction Pack" to "Pack de reacciones",
    "Sticker type" to "Tipo de sticker",
    "Photos and still images. Each sticker is under 100 KB." to
        "Fotos e imágenes fijas. Cada sticker pesa menos de 100 KB.",
    "Videos and GIFs, max 10 seconds. Each sticker is under 500 KB." to
        "Videos y GIFs, máximo 10 segundos. Cada sticker pesa menos de 500 KB.",
    "Card color" to "Color de la tarjeta",
    "Untitled pack" to "Pack sin nombre",
    "This removes the pack and all its stickers from this device. Packs already added to WhatsApp will stop working." to
        "Esto borra el pack y todos sus stickers de este dispositivo. Los packs que ya estén en WhatsApp van a dejar de funcionar.",
    "Rename pack" to "Renombrar pack",
    "Rename" to "Renombrar",
    "This pack is gone" to "Este pack ya no está",
    "Bump happens automatically on every add, delete, reorder, tray or alt-text change." to
        "La versión sube sola con cada alta, baja, reordenamiento, cambio de ícono o de texto alternativo.",
    "Duplicate" to "Duplicar",
    "Duplicate pack" to "Duplicar pack",
    "Add to WhatsApp" to "Agregar a WhatsApp",
    "Add with copies" to "Agregar con copias",
    "WhatsApp needs 3 stickers" to "WhatsApp necesita 3 stickers",
    "WhatsApp normally needs 3. If it rejects this mini pack, use Add with copies." to
        "WhatsApp normalmente necesita 3. Si rechaza este pack mini, usá Agregar con copias.",
    "Mini pack: WhatsApp may accept it. If it rejects the pack, add copies." to
        "Pack mini: puede que WhatsApp lo acepte. Si lo rechaza, agregá copias.",
    "WhatsApp normally requires at least 3 stickers. Some WhatsApp versions accept fewer; if this pack is rejected, add copies." to
        "WhatsApp normalmente exige al menos 3 stickers. Algunas versiones aceptan menos; si rechaza este pack, agregá copias.",
    "Add copies and retry" to "Agregar copias y reintentar",
    "WhatsApp may still need 3 stickers. You can add copies and try again." to
        "Puede que WhatsApp todavía necesite 3 stickers. Podés agregar copias e intentar de nuevo.",
    "This pack already has 3 or more stickers" to "Este pack ya tiene 3 stickers o más",
    "Add at least one sticker" to "Agregá al menos un sticker",
    "WhatsApp needs 3; we can complete it with copies when you send." to
        "WhatsApp necesita 3; al enviar, lo completamos con copias.",
    "Add copies and send" to "Agregar copias y enviar",
    "Adding copies" to "Agregando copias",
    "Add at least one sticker first" to "Primero agregá al menos un sticker",
    "Could not prepare this pack" to "No se pudo preparar este pack",
    "Only 1 sticker here. WhatsApp needs at least 3, so 2 identical copies will be added when you send. You can replace the copies with real stickers later." to
        "Acá hay un solo sticker. WhatsApp necesita al menos 3, así que al enviar se van a agregar 2 copias idénticas. Después podés reemplazarlas por stickers de verdad.",
    "Only 2 stickers here. WhatsApp needs at least 3, so 1 identical copy will be added when you send. You can replace it with a real sticker later." to
        "Acá hay 2 stickers. WhatsApp necesita al menos 3, así que al enviar se va a agregar 1 copia idéntica. Después podés reemplazarla por un sticker de verdad.",
    "Re-sync" to "Resincronizar",
    "Empty" to "Vacío",
    "Mini pack" to "Pack mini",
    "Turn them into stickers in one go." to "Convertilos en stickers de una vez.",

    // ---------------- pack
    "Static pack" to "Pack estático",
    "Animated pack" to "Pack animado",
    "Pack doctor" to "Diagnóstico del pack",
    "Empty canvas" to "Lienzo vacío",
    "Add a video or GIF to start. You'll preview the trim and size before encoding." to
        "Agregá un video o GIF para empezar. Vas a ver el recorte y el tamaño antes de codificar.",
    "Add photos to start. Quick add them as-is, or edit each one in the studio." to
        "Agregá fotos para empezar. Podés sumarlas tal cual o editar cada una en el estudio.",
    "Arrange" to "Ordenar",
    "Tap two to swap" to "Tocá dos para cambiarlas de lugar",
    "Never sent to WhatsApp" to "Nunca se envió a WhatsApp",
    "Changed since last send" to "Cambió desde el último envío",
    "WhatsApp has this version" to "WhatsApp tiene esta versión",
    "Ready for WhatsApp" to "Listo para WhatsApp",
    "Open pack doctor" to "Abrir diagnóstico del pack",
    "WhatsApp contract" to "Contrato de WhatsApp",
    "Pack ID" to "ID del pack",
    "Pack actions" to "Acciones del pack",
    "Encoded first frame" to "Primer cuadro codificado",
    "Tray icon" to "Ícono de bandeja",
    "missing" to "falta",
    "Add to static pack" to "Agregar al pack estático",
    "Add to animated pack" to "Agregar al pack animado",
    "Quick add converts photos exactly as they are. Edit opens the full studio for each photo you pick." to
        "El agregado rápido convierte las fotos tal como están. Editar abre el estudio completo para cada foto que elijas.",
    "You will preview the selected trim and estimated file size before encoding. Frame 0 is what WhatsApp loops on." to
        "Vas a ver el recorte elegido y una estimación del tamaño antes de codificar. El cuadro 0 es el que WhatsApp repite.",
    "Quick add photos" to "Agregar fotos rápido",
    "No editing - great for memes, screenshots and ready-made art" to
        "Sin editar: ideal para memes, capturas y arte ya listo",
    "Edit photos one by one" to "Editar foto por foto",
    "Pick one or many, then cut out, outline and caption each" to
        "Elegí una o varias, y recortá, poné contorno y texto a cada una",
    "Remove backgrounds automatically" to "Quitar fondos automáticamente",
    "Applies to quick add. The editor also has a brush for touch-ups." to
        "Se aplica al agregado rápido. El editor también tiene un pincel para retoques.",
    "From inbox" to "Desde la bandeja",
    "Use photos or clips shared into Stickered" to "Usá fotos o clips compartidos a Stickered",
    "A pack needs at least 3 stickers before WhatsApp accepts it." to
        "Un pack necesita al menos 3 stickers para que WhatsApp lo acepte.",
    "Pick a video or GIF" to "Elegí un video o GIF",
    "Trim, crop, preview motion and check the size" to "Recortá, encuadrá, mirá el movimiento y revisá el tamaño",

    // ---------------- detail + doctor
    "Sticker detail" to "Detalle del sticker",
    "Sticker preview" to "Vista previa del sticker",
    "max 500 KB" to "máx. 500 KB",
    "max 100 KB" to "máx. 100 KB",
    "Emojis" to "Emojis",
    "None - WhatsApp needs at least one" to "Ninguno: WhatsApp necesita al menos uno",
    "Accessibility text" to "Texto de accesibilidad",
    "Replace image" to "Reemplazar imagen",
    "Use as tray icon" to "Usar como ícono de bandeja",
    "Delete this sticker?" to "¿Eliminar este sticker?",
    "It will be removed from the pack immediately." to "Se va a quitar del pack ahora mismo.",
    "WhatsApp needs 1 to 3 emojis for every sticker. They power search and suggestions." to
        "WhatsApp necesita de 1 a 3 emojis por sticker. Sirven para buscar y sugerir.",
    "Nothing selected" to "Nada seleccionado",
    "Custom emoji" to "Emoji personalizado",
    "Describe the sticker" to "Describí el sticker",
    "Everything checks out" to "Todo en orden",
    "This pack can be imported by WhatsApp right now." to "WhatsApp puede importar este pack ahora mismo.",
    "WhatsApp will reject this pack until every blocker is fixed." to
        "WhatsApp va a rechazar este pack hasta que corrijas todo.",
    "Static, 100 KB cap" to "Estático, límite 100 KB",
    "Animated, 500 KB cap, 10 s max" to "Animado, límite 500 KB, 10 s máx.",
    "WhatsApp handoff" to "Entrega a WhatsApp",
    "never" to "nunca",
    "3 to 30 stickers" to "De 3 a 30 stickers",
    "exactly 512 × 512 px" to "exactamente 512 × 512 px",
    "≤ 100 KB, single frame" to "≤ 100 KB, un solo cuadro",
    "≤ 500 KB, ≤ 10 s, frames ≥ 8 ms" to "≤ 500 KB, ≤ 10 s, cuadros ≥ 8 ms",
    "1 to 3 per sticker" to "De 1 a 3 por sticker",
    "125 static / 255 animated chars" to "125 estático / 255 animado",
    "Image" to "Imagen",
    "Video" to "Video",
    "Video size" to "Tamaño del video",
    "Opacity" to "Opacidad",
    "Center" to "Centrar",
    "Fill frame" to "Rellenar",
    "Remove layer" to "Eliminar capa",
    "Add image" to "Agregar imagen",
    "Add emoji" to "Agregar emoji",
    "Your text" to "Tu texto",
    "No layers yet. Add an image, text or emoji." to
        "Todavía no hay capas. Agregá una imagen, texto o emoji.",
    "Select a layer to edit it. Drag on the preview to move the selected layer; with nothing selected, you pan the video." to
        "Elegí una capa para editarla. Arrastrá en la vista previa para mover la capa elegida; si no hay ninguna, movés el video.",
    "Drag on the preview to move the selected layer. With nothing selected, you move the video." to
        "Arrastrá en la vista previa para mover la capa elegida. Si no hay ninguna, movés el video.",
    "Pinch the preview to resize the video or the selected layer." to
        "Pellizcá la vista previa para cambiar el tamaño del video o de la capa elegida.",
    "Max animation" to "Animación máxima",
    "10 seconds" to "10 segundos",
    "No emoji assigned" to "Sin emoji asignado",
    "No stickers added" to "No se agregó ningún sticker",
    "Alt text" to "Texto alternativo",
    "Sticker sounds are not supported by this build" to "Esta versión no soporta sonidos en los stickers",
    "Assign at least one emoji" to "Asigná al menos un emoji",
    "At most 3 emojis per sticker" to "Como máximo 3 emojis por sticker",
    "File is missing" to "Falta el archivo",
    "Not a readable WebP file" to "No es un archivo WebP legible",
    "Exceeds 500 KB" to "Supera los 500 KB",
    "Exceeds 100 KB" to "Supera los 100 KB",
    "A frame is shorter than 8 ms" to "Un cuadro dura menos de 8 ms",
    "Longer than 10 seconds" to "Dura más de 10 segundos",
    "Pack is animated, sticker is static" to "El pack es animado, pero el sticker es estático",
    "Pack is static, sticker is animated" to "El pack es estático, pero el sticker es animado",
    "Pack has no tray icon yet" to "El pack todavía no tiene ícono de bandeja",
    "Tray icon file is missing" to "Falta el archivo del ícono de bandeja",
    "Tray icon is not a readable WebP" to "El ícono de bandeja no es un WebP legible",
    "Tray icon must be static" to "El ícono de bandeja debe ser estático",
    "Tray icon exceeds 50 KB" to "El ícono de bandeja supera los 50 KB",
    "Tray icon must be between 24 and 512 px" to "El ícono de bandeja debe medir entre 24 y 512 px",
    "Pack name is empty" to "El nombre del pack está vacío",
    "Pack name is longer than 128 characters" to "El nombre del pack supera los 128 caracteres",
    "Publisher name is empty" to "El nombre del autor está vacío",
    "Publisher name is longer than 128 characters" to "El nombre del autor supera los 128 caracteres",
    "Pack identifier is empty" to "El identificador del pack está vacío",
    "Pack identifier is longer than 128 characters" to "El identificador del pack supera los 128 caracteres",
    "Pack identifier has unsupported characters" to "El identificador del pack tiene caracteres no permitidos",
    "Pack identifier cannot contain '..'" to "El identificador del pack no puede contener '..'",
    "A pack can hold at most 30 stickers" to "Un pack puede tener como máximo 30 stickers",

    // ---------------- studio
    "Sticker studio" to "Estudio de stickers",
    "Discard this photo?" to "¿Descartar esta foto?",
    "Discard changes?" to "¿Descartar cambios?",
    "Your edits to this sticker will be lost." to "Se van a perder los cambios de este sticker.",
    "This photo will be discarded." to "Esta foto se va a descartar.",
    "Auto-add the rest?" to "¿Agregar el resto automáticamente?",
    "Auto-add" to "Agregar automáticamente",
    "Auto-add rest" to "Agregar resto",
    "Studio closed" to "Estudio cerrado",
    "Pick an image again to start a sticker." to "Elegí una imagen de nuevo para empezar un sticker.",
    "Pack not found" to "Pack no encontrado",
    "It may have been deleted." to "Puede que se haya eliminado.",
    "Cutout" to "Recorte",
    "Outline" to "Contorno",
    "Adjust" to "Ajustar",
    "Remove background" to "Quitar fondo",
    "Run cutout again" to "Volver a recortar",
    "Reset brush" to "Reiniciar pincel",
    "Undo cutout" to "Deshacer recorte",
    "Erase" to "Borrar",
    "Restore" to "Restaurar",
    "Paint over areas to bring them back." to "Pintá sobre las zonas para recuperarlas.",
    "Paint on the preview to erase leftovers. AI cutout works best on people and single objects." to
        "Pintá sobre la vista previa para borrar restos. El recorte con IA funciona mejor con personas y objetos únicos.",
    "Subject AI" to "IA de sujeto",
    "Person cutout (offline)" to "Recorte de personas (sin conexión)",
    "Subject model is still downloading" to "El modelo de sujeto todavía se está descargando",
    "Subject model unavailable" to "Modelo de sujeto no disponible",
    "No clear subject found" to "No se encontró un sujeto claro",
    "Background removal failed. Try a clearer photo." to "No se pudo quitar el fondo. Probá con una foto más clara.",
    "No foreground subject found. Try a clearer photo or use the eraser." to
        "No se encontró un sujeto. Probá con una foto más clara o usá el borrador.",
    "Cutout failed" to "El recorte falló",
    "Die-cut outline" to "Contorno troquelado",
    "White edge keeps stickers readable on any wallpaper." to
        "El borde blanco mantiene los stickers legibles en cualquier fondo.",
    "Drop shadow" to "Sombra",
    "A soft offset silhouette behind the sticker." to "Una silueta suave desplazada detrás del sticker.",
    "Text layers" to "Capas de texto",
    "Add a caption to the sticker. Drag it on the preview to position it." to
        "Agregá un texto al sticker. Arrastralo en la vista previa para ubicarlo.",
    "Select a text layer to edit it." to "Elegí una capa de texto para editarla.",
    "Drag the text to place it" to "Arrastrá el texto para ubicarlo",
    "Fit with padding" to "Ajustar con margen",
    "Crop to square" to "Recortar a cuadrado",
    "Rotate" to "Rotar",
    "Flip" to "Voltear",
    "Reset" to "Restablecer",
    "Trim transparent edges" to "Recortar bordes transparentes",
    "Removes empty space left by background removal." to "Quita el espacio vacío que deja el recorte de fondo.",
    "Auto-compressed to fit WhatsApp" to "Se comprime automáticamente para WhatsApp",
    "Sticker added" to "Sticker agregado",
    "Sticker replaced" to "Sticker reemplazado",
    "Sticker removed" to "Sticker eliminado",
    "Sticker updated" to "Sticker actualizado",
    "Sticker could not be decoded" to "No se pudo decodificar el sticker",
    "Sticker file is missing" to "Falta el archivo del sticker",
    "Could not copy sticker" to "No se pudo copiar el sticker",
    "Could not replace sticker" to "No se pudo reemplazar el sticker",
    "Could not write sticker file" to "No se pudo escribir el archivo del sticker",
    "Could not write tray icon" to "No se pudo escribir el ícono de bandeja",
    "Could not update tray" to "No se pudo actualizar el ícono de bandeja",
    "Could not update sticker" to "No se pudo actualizar el sticker",
    "Could not remove sticker" to "No se pudo eliminar el sticker",
    "Could not rearrange" to "No se pudo reordenar",

    // ---------------- animated
    "Animated sticker" to "Sticker animado",
    "500 KB cap" to "límite 500 KB",
    "Nothing loaded" to "No hay nada cargado",
    "Pick a video or GIF from a pack to start." to "Elegí un video o GIF desde un pack para empezar.",
    "Trim clip" to "Recortar clip",
    "WhatsApp plays frame 0 first, so start on a clear pose. Max 10 s." to
        "WhatsApp muestra primero el cuadro 0, así que empezá con una pose clara. Máx. 10 s.",
    "Framing" to "Encuadre",
    "Encode sticker" to "Codificar sticker",
    "Adaptive ladder: 15 fps → 8 fps, quality 78 → 24, stopping under 500 KB." to
        "Escalera adaptativa: 15 fps → 8 fps, calidad 78 → 24, hasta quedar bajo 500 KB.",
    "Over cap" to "Supera el límite",
    "Encoded" to "Codificado",
    "Re-encode with new settings" to "Volver a codificar con otros ajustes",
    "Pause preview" to "Pausar vista previa",
    "Play preview" to "Reproducir vista previa",
    "Estimated size" to "Tamaño estimado",
    "Preview" to "Vista previa",
    "First quality pass" to "Primera pasada de calidad",
    "Estimated over 500 KB. Trim a shorter window or crop harder before encoding." to
        "La estimación supera los 500 KB. Recortá una ventana más corta o encuadrá más cerrado antes de codificar.",
    "Still over 500 KB. Trim a shorter window or crop harder." to
        "Todavía supera los 500 KB. Recortá una ventana más corta o encuadrá más cerrado.",
    "No preview frames" to "Sin cuadros de vista previa",
    "Animation preview" to "Vista previa de la animación",
    "Select at least a fraction of a second" to "Elegí al menos una fracción de segundo",
    "Could not read this media" to "No se pudo leer este contenido",
    "Could not encode any frames from this media" to "No se pudo codificar ningún cuadro de este contenido",
    "This animation is still over 500 KB" to "Esta animación todavía supera los 500 KB",
    "Encode the clip first" to "Primero codificá el clip",
    "Animated sticker added" to "Sticker animado agregado",
    "Could not add the sticker" to "No se pudo agregar el sticker",
    "Could not save the sticker" to "No se pudo guardar el sticker",

    // ---------------- inbox
    "Inbox" to "Bandeja",
    "Inbox empty" to "La bandeja está vacía",
    "Inbox cleared" to "Bandeja vaciada",
    "Share photos or videos to Stickered from Gallery, Chrome or any app to collect them here." to
        "Compartí fotos o videos a Stickered desde Galería, Chrome o cualquier app para juntarlos acá.",
    "Photos" to "Fotos",
    "Videos & GIFs" to "Videos y GIFs",
    "Auto: Shared stickers" to "Auto: Stickers compartidos",
    "Auto: Shared motion" to "Auto: Movimiento compartido",
    "Shared clip" to "Clip compartido",
    "Shared photo" to "Foto compartida",
    "Items are copied into Stickered while importing. Imports are removed from the inbox automatically." to
        "Los elementos se copian a Stickered durante la importación. Después se quitan de la bandeja automáticamente.",
    "That media could not be converted" to "No se pudo convertir ese contenido",
    "Nothing could be imported" to "No se pudo importar nada",
    "Could not create pack" to "No se pudo crear el pack",
    "Pack deleted" to "Pack eliminado",
    "Delete failed" to "No se pudo eliminar",
    "Duplicate failed" to "No se pudo duplicar",
    "Rename failed" to "No se pudo renombrar",
    "Renamed" to "Nombre actualizado",
    "Temporary files cleared" to "Temporales eliminados",
    "Could not read the GIF" to "No se pudo leer el GIF",
    "Could not decode the GIF" to "No se pudo decodificar el GIF",

    // ---------------- settings
    "Language" to "Idioma",
    "The app updates immediately." to "La app se actualiza al toque.",
    "Defaults apply to new stickers and batch imports." to
        "Los valores por defecto se aplican a stickers nuevos e importaciones en lote.",
    "Identity" to "Identidad",
    "Publisher name" to "Nombre del autor",
    "Used for new packs. Shown in WhatsApp's pack info." to
        "Se usa para packs nuevos. Aparece en la información del pack en WhatsApp.",
    "Default sticker look" to "Apariencia por defecto de los stickers",
    "Contrast outline" to "Contorno de contraste",
    "Keeps stickers legible on dark wallpapers." to "Mantiene los stickers legibles en fondos oscuros.",
    "Outline width" to "Grosor del contorno",
    "Safe margin" to "Margen seguro",
    "Auto-remove backgrounds" to "Quitar fondos automáticamente",
    "Runs ML Kit cutout on every batch import. Slower, but tidy." to
        "Aplica el recorte de ML Kit en cada importación en lote. Más lento, pero prolijo.",
    "Default emoji" to "Emoji por defecto",
    "WhatsApp requires at least one emoji per sticker." to "WhatsApp necesita al menos un emoji por sticker.",
    "Appearance" to "Apariencia",
    "System" to "Sistema",
    "Light" to "Claro",
    "Dark" to "Oscuro",
    "Storage" to "Almacenamiento",
    "Sticker library" to "Biblioteca de stickers",
    "Local library" to "Biblioteca local",
    "Every pack is served to WhatsApp through the official ContentProvider contract. Nothing leaves your phone. Keep Stickered installed or your packs disappear from the sticker tray." to
        "Cada pack se entrega a WhatsApp mediante el contrato oficial de ContentProvider. Nada sale de tu teléfono. Mantené Stickered instalado o tus packs desaparecen de la bandeja de stickers.",
    "Sticker caps: 3–30 per pack · 512×512 · 100 KB static / 500 KB animated · 10 s max" to
        "Límites: 3–30 por pack · 512×512 · 100 KB estático / 500 KB animado · 10 s máx.",

    // ---------------- whatsapp / root
    "Send to which WhatsApp?" to "¿A qué WhatsApp lo enviás?",
    "WhatsApp rejected this pack" to "WhatsApp rechazó este pack",
    "WhatsApp is not installed" to "WhatsApp no está instalado",
    "Install WhatsApp to add this pack" to "Instalá WhatsApp para agregar este pack",
    "This pack is not ready yet" to "Este pack todavía no está listo",
    "WhatsApp did not add this pack. Try again and confirm the add dialog inside WhatsApp." to
        "WhatsApp no agregó este pack. Probá de nuevo y confirmá el diálogo dentro de WhatsApp.",
    "Could not open WhatsApp's sticker importer. Update WhatsApp and try again." to
        "No se pudo abrir el importador de stickers de WhatsApp. Actualizá WhatsApp e intentá de nuevo.",
    "WhatsApp" to "WhatsApp",
    "WhatsApp Business" to "WhatsApp Business",
    "That file is not a valid WebP image" to "Ese archivo no es una imagen WebP válida",
    "Stickers must be 512 x 512" to "Los stickers deben ser de 512 x 512",
    "Animated packs need video stickers, not still images" to "Los packs animados necesitan videos, no imágenes fijas",
    "Animated packs accept videos and GIFs, not still images" to
        "Los packs animados aceptan videos y GIFs, no imágenes fijas",
    "Animated packs accept videos and GIFs only" to "Los packs animados aceptan solo videos y GIFs",
    "Animated packs only accept videos and GIFs" to "Los packs animados aceptan solo videos y GIFs",
    "This is an animated pack, but the sticker has only one frame" to
        "Este es un pack animado, pero el sticker tiene un solo cuadro",
    "Animated stickers may last at most 10 seconds" to "Los stickers animados pueden durar como máximo 10 segundos",
    "Every animation frame must show for at least 8 ms" to "Cada cuadro debe mostrarse al menos 8 ms",
    "Animated sticker exceeds 500 KB" to "El sticker animado supera los 500 KB",
    "This is a static pack, but the sticker is animated" to "Este es un pack estático, pero el sticker es animado",
    "Sticker exceeds 100 KB" to "El sticker supera los 100 KB",
    "This pack is full (30 stickers)" to "Este pack está lleno (30 stickers)",
    "Added to WhatsApp" to "Agregado a WhatsApp",
    "Already in WhatsApp" to "Ya estaba en WhatsApp",
    "Cannot open image" to "No se pudo abrir la imagen",
    "Cannot decode image" to "No se pudo decodificar la imagen",
    "Unsupported image format" to "Formato de imagen no soportado",
    "Bad canvas size" to "Tamaño de lienzo inválido",
    "No frames to mux" to "No hay cuadros para empaquetar",
)

val SpanishStrings = AppStrings(AppLanguage.ES_AR, esArTranslations, esArRules)
val EnglishStrings = AppStrings(AppLanguage.EN)

@Composable
fun tr(text: String): String = LocalStrings.current.t(text)

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
    translate: Boolean = true,
) {
    val strings = LocalStrings.current
    Text(
        text = if (translate) strings.t(text) else text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}
