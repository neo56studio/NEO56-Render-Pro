package com.neo56.renderpro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(NeoGradient),
            contentAlignment = Alignment.Center
        ) { Text("▶", color = Color.White, fontSize = 13.sp) }
        Spacer(Modifier.width(9.dp))
        Text("NEO56", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
        Spacer(Modifier.width(6.dp))
        Text("Render Pro", color = Faint, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String) {
    Spacer(Modifier.height(18.dp))
    Text(title, style = MaterialTheme.typography.headlineMedium, color = Ink)
    Text(subtitle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Faint,
        modifier = Modifier.padding(top = 20.dp, bottom = 9.dp)
    )
}

@Composable
fun NeoCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Color.White).border(1.dp, Line, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) { content() }
}

@Composable
fun GradientButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (enabled) NeoGradient else androidx.compose.ui.graphics.SolidColor(ChipBg))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 17.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (enabled) Color.White else Faint,
            fontWeight = FontWeight.Bold, fontSize = 15.5.sp
        )
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.White).border(1.5.dp, Line, RoundedCornerShape(18.dp))
            .clickable { onClick() }.padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun NeoChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .background(if (selected) Ink else ChipBg)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text, color = if (selected) Color.White else Color(0xFF555B64),
            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun ToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) {
            androidx.compose.foundation.layout.Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Violet, checkedThumbColor = Color.White,
                uncheckedTrackColor = ChipBg, uncheckedBorderColor = Line
            )
        )
    }
}

@Composable
fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(16.dp)).padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "−", fontSize = 18.sp, color = if (value > min) Ink else Faint,
                modifier = Modifier.clickable { if (value > min) onChange(value - 1) }
                    .padding(horizontal = 8.dp)
            )
            Text("$value", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
            Text(
                "+", fontSize = 18.sp, color = if (value < max) Ink else Faint,
                modifier = Modifier.clickable { if (value < max) onChange(value + 1) }
                    .padding(horizontal = 8.dp)
            )
        }
        Text(
            label.uppercase(), fontSize = 9.5.sp, color = Faint,
            fontWeight = FontWeight.Bold, letterSpacing = 1.sp
        )
    }
}
