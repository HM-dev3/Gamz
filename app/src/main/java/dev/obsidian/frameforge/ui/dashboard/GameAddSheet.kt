package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.data.LibraryApp
import dev.obsidian.frameforge.ui.components.ActionCapsule
import dev.obsidian.frameforge.ui.components.CachedAppIcon
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.TagChip
import dev.obsidian.frameforge.ui.theme.CrispWhite
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PureBlack
import dev.obsidian.frameforge.ui.theme.RaisedBlack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameAddSheet(
    allApps: List<LibraryApp>,
    libraryPackages: Set<String>,
    hiddenCount: Int,
    onToggle: (LibraryApp, Boolean) -> Unit,
    onRestoreHidden: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = allApps.filter { app ->
        query.isBlank() ||
            app.label.contains(query, ignoreCase = true) ||
            app.packageName.contains(query, ignoreCase = true)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RaisedBlack,
        contentColor = CrispWhite,
        dragHandle = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(CrispWhite.copy(alpha = 0.20f))
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            MicroHeader("APP & GAME LIBRARY")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "ADD TITLE",
                    color = CrispWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = "${libraryPackages.size} IN LIBRARY",
                    color = CrispWhite.copy(alpha = 0.45f),
                    style = NumericStyle.copy(fontSize = 10.sp),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            LibrarySearchField(value = query, onValueChange = { query = it })
            Spacer(Modifier.height(10.dp))
            if (hiddenCount > 0) {
                ActionCapsule(
                    label = "RESTORE ALL HIDDEN APPS ($hiddenCount)",
                    filled = false,
                    onClick = onRestoreHidden
                )
                Spacer(Modifier.height(10.dp))
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(460.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val added = app.packageName in libraryPackages
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(app, !added) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CachedAppIcon(packageName = app.packageName, versionCode = app.versionCode, label = app.label, size = 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    color = if (added) CrispWhite else CrispWhite.copy(alpha = 0.9f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                                Text(
                                    text = app.packageName,
                                    color = CrispWhite.copy(alpha = 0.35f),
                                    style = NumericStyle.copy(fontSize = 9.sp),
                                    maxLines = 1
                                )
                            }
                            if (added) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TagChip("ADDED")
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "REMOVE",
                                        color = CrispWhite.copy(alpha = 0.55f),
                                        style = NumericStyle.copy(fontSize = 9.sp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .border(0.75.dp, CrispWhite.copy(alpha = 0.5f), CircleShape)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "+ ADD",
                                        color = CrispWhite,
                                        style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                        PrecisionDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySearchField(value: String, onValueChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = NumericStyle.copy(fontSize = 12.sp, color = CrispWhite),
            cursorBrush = SolidColor(CrispWhite),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(modifier = Modifier.padding(vertical = 6.dp)) {
                    if (value.isEmpty()) {
                        Text(
                            text = "Search apps and games",
                            color = CrispWhite.copy(alpha = 0.35f),
                            style = NumericStyle.copy(fontSize = 12.sp)
                        )
                    }
                    inner()
                }
            }
        )
        PrecisionDivider()
    }
}
