package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** Liniennummer in Linienfarbe, z. B. „18“ oder „S12“. */
@Composable
fun LineBadge(
    name: String,
    color: Color,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    Text(
        text = name,
        color = textColor,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .semantics { contentDescription = "Linie $name" }
            .background(color, RoundedCornerShape(6.dp))
            .defaultMinSize(minWidth = 36.dp)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .wrapContentSize(Alignment.Center),
    )
}

@Preview
@Composable
private fun LineBadgePreview() {
    LineBadge(name = "18", color = Color(0xFF0B79C1))
}
