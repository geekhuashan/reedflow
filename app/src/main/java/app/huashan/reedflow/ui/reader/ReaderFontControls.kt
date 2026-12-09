package app.huashan.reedflow.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.ui.components.ReederCoralPillSwitch
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette

@Composable
internal fun ReaderBodyStyleControls(
    preferences: ReaderPreferences,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit
) {
    ReaderStyleSwitch("Bold body text", preferences.readerBodyBold) { bold ->
        onUpdatePreference { it.copy(readerBodyBold = bold) }
    }
    ReaderStyleSwitch("Italic body text", preferences.readerBodyItalic) { italic ->
        onUpdatePreference { it.copy(readerBodyItalic = italic) }
    }
}

@Composable
private fun ReaderStyleSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 16.sp, color = LocalReedFlowPalette.current.primaryInk)
        ReederCoralPillSwitch(checked = checked, onCheckedChange = onChange)
    }
}
