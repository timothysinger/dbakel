package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.ui.theme.BrandColors
import de.cologne.navigator.core.ui.theme.card

@Composable
private fun searchFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.card,
    unfocusedContainerColor = MaterialTheme.colorScheme.card,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.primary,
)

private val SearchKeyboard = KeyboardOptions(imeAction = ImeAction.Search)

/** Einzeiliges Suchfeld in Pillenform, in der ganzen App gleich. */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailingIcon: @Composable (() -> Unit)? = null,
) = TextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
    trailingIcon = trailingIcon,
    singleLine = true,
    keyboardOptions = SearchKeyboard,
    shape = CircleShape,
    colors = searchFieldColors(),
)

/** Wie oben, mit Kontrolle über den Cursor. */
@Composable
fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailingIcon: @Composable (() -> Unit)? = null,
) = TextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
    trailingIcon = trailingIcon,
    singleLine = true,
    keyboardOptions = SearchKeyboard,
    shape = CircleShape,
    colors = searchFieldColors(),
)

/** Hauptknopf einer Seite: hoch, pillenförmig, im Violett des App-Icons (auch im dunklen Design). */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(containerColor = BrandColors.Violet, contentColor = BrandColors.OnViolet),
    content: @Composable RowScope.() -> Unit,
) = Button(
    onClick = onClick,
    modifier = modifier.heightIn(min = 54.dp),
    enabled = enabled,
    colors = colors,
    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
    content = content,
)
