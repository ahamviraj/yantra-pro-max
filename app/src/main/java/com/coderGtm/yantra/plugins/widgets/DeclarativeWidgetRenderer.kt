package com.coderGtm.yantra.plugins.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val placeholderRegex = Regex("\\{\\{\\s*([A-Za-z0-9_.-]+)\\s*\\}\\}")

fun resolveTemplateText(template: String, state: Map<String, String>): String {
    return placeholderRegex.replace(template) { match ->
        val key = match.groupValues[1]
        state[key] ?: ""
    }
}

fun parseHexColorOrNull(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> null
        }
    }.getOrNull()
}

@Composable
fun DeclarativeWidgetRenderer(
    templateJson: String,
    state: Map<String, String>,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val root = runCatching { JSONObject(templateJson) }.getOrNull()
    if (root == null) {
        Box(modifier = modifier.padding(8.dp), contentAlignment = Alignment.Center) {
            Text("Invalid widget template", color = Color.Red, fontSize = 12.sp)
        }
        return
    }
    RenderNode(node = root, state = state, onAction = onAction, modifier = modifier)
}

@Composable
private fun RenderNode(
    node: JSONObject,
    state: Map<String, String>,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val type = node.optString("type", "column").lowercase()
    val cornerRadius = node.optInt("cornerRadius", 12).coerceAtLeast(0).dp
    val paddingDp = node.optInt("padding", 0).coerceAtLeast(0).dp
    val bgColor = parseHexColorOrNull(node.optString("background", ""))
    val action = node.optString("action", "").takeIf { it.isNotBlank() }

    val nodeModifier = modifier
        .clip(RoundedCornerShape(cornerRadius))
        .let { m -> if (bgColor != null) m.background(bgColor) else m }
        .let { m -> if (action != null && type != "button") m.clickable { onAction(action) } else m }
        .let { m -> if (paddingDp > 0.dp) m.padding(paddingDp) else m }

    when (type) {
        "column" -> {
            val spacing = node.optInt("spacing", 4).coerceAtLeast(0).dp
            Column(
                modifier = nodeModifier,
                verticalArrangement = Arrangement.spacedBy(spacing),
                horizontalAlignment = parseHorizontalAlignment(node.optString("align", "start"))
            ) {
                RenderChildren(node.optJSONArray("children"), state, onAction)
            }
        }
        "row" -> {
            val spacing = node.optInt("spacing", 6).coerceAtLeast(0).dp
            Row(
                modifier = nodeModifier,
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RenderChildren(node.optJSONArray("children"), state, onAction)
            }
        }
        "box" -> {
            Box(
                modifier = nodeModifier,
                contentAlignment = Alignment.Center
            ) {
                RenderChildren(node.optJSONArray("children"), state, onAction)
            }
        }
        "text" -> {
            val text = resolveTemplateText(node.optString("text", ""), state)
            val color = parseHexColorOrNull(node.optString("color", "")) ?: Color.White
            val fontSize = node.optDouble("fontSize", 14.0).toFloat().sp
            val weight = if (node.optBoolean("bold", false)) FontWeight.Bold else FontWeight.Normal
            val maxLines = node.optInt("maxLines", 3).coerceAtLeast(1)
            Text(
                text = text,
                color = color,
                fontSize = fontSize,
                fontWeight = weight,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = nodeModifier
            )
        }
        "button" -> {
            val label = resolveTemplateText(node.optString("label", "Action"), state)
            val btnAction = action ?: "lua:click"
            Button(
                onClick = { onAction(btnAction) },
                modifier = nodeModifier
            ) {
                Text(text = label)
            }
        }
        "progress" -> {
            val raw = resolveTemplateText(node.optString("value", "0"), state).toFloatOrNull() ?: 0f
            val clamped = raw.coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { clamped },
                modifier = nodeModifier.fillMaxWidth()
            )
        }
        "spacer" -> {
            val size = node.optInt("size", 8).coerceAtLeast(0).dp
            Spacer(modifier = Modifier.width(size).height(size))
        }
        else -> {
            Box(modifier = nodeModifier.fillMaxSize())
        }
    }
}

@Composable
private fun RenderChildren(
    children: JSONArray?,
    state: Map<String, String>,
    onAction: (String) -> Unit
) {
    if (children == null) return
    for (i in 0 until children.length()) {
        val child = children.optJSONObject(i) ?: continue
        RenderNode(node = child, state = state, onAction = onAction)
    }
}

private fun parseHorizontalAlignment(align: String): Alignment.Horizontal {
    return when (align.lowercase()) {
        "center" -> Alignment.CenterHorizontally
        "end" -> Alignment.End
        else -> Alignment.Start
    }
}
