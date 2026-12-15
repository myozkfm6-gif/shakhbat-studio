package com.vibetoon.ui.shell

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Folder as FolderOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.paint.BrushLibrary
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.8.17: группы кистей в меню (обычное меню кистей и окно «Кисти» полного экрана). Ряд фишек: «Все» (с «Недавними»
 * сверху), группы и «+ Группа». Долгое нажатие на группу - переименовать или удалить. Положить кисть в группу -
 * значок папки в строке кисти ([BrushGroupButton]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BrushGroupChips(vm: MainViewModel, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val groups by vm.brushGroups.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<String?>(null) }
    var renameFor by remember { mutableStateOf<BrushLibrary.Group?>(null) }
    var create by remember { mutableStateOf(false) }
    Row(modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        GroupChip("Все", selected == BrushLibrary.ALL, Modifier.coachTarget("brush:groups:all"), onClick = { onSelect(BrushLibrary.ALL) })
        for (g in groups.groups) Box {
            GroupChip(g.name, selected == g.id, Modifier, count = groups.count(g.id), onClick = { onSelect(g.id) }, onLong = { menuFor = g.id })
            DropdownMenu(expanded = menuFor == g.id, onDismissRequest = { menuFor = null }) {
                DropdownMenuItem(text = { Text("Переименовать группу") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                    onClick = { menuFor = null; renameFor = g })
                DropdownMenuItem(text = { Text("Удалить группу (кисти останутся)") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                    onClick = { menuFor = null; vm.deleteBrushGroup(g.id); if (selected == g.id) onSelect(BrushLibrary.ALL) })
            }
        }
        Row(
            Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).coachTarget("brush:groups:add")
                .combinedClickable(onClick = { create = true }).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CreateNewFolder, L("Новая группа кистей"), Modifier.size(18.dp))
            Text("Группа", fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
        }
    }
    if (create) GroupNameDialog("Новая группа кистей", "", onDone = { name -> create = false; vm.addBrushGroup(name)?.let(onSelect) }, onDismiss = { create = false })
    renameFor?.let { g -> GroupNameDialog("Имя группы", g.name, onDone = { name -> renameFor = null; vm.renameBrushGroup(g.id, name) }, onDismiss = { renameFor = null }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupChip(label: String, on: Boolean, modifier: Modifier, count: Int? = null, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp))
            .background(if (on) cs.primaryContainer else Color.Transparent)
            .border(1.dp, if (on) cs.primary else cs.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (count != null) Icon(Icons.Default.Folder, null, Modifier.size(14.dp).padding(end = 2.dp))
        Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text(" $count", fontSize = 11.sp, maxLines = 1, color = cs.onSurface.copy(alpha = 0.6f))
    }
}

/** Заголовок раздела меню кистей («Недавние», «Все кисти») или подсказка пустой группы. */
@Composable
internal fun BrushSectionHeader(text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (text == BrushLibrary.RECENT) Icon(Icons.Default.History, null, Modifier.size(14.dp).padding(end = 4.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, fontSize = if (text == BrushLibrary.EMPTY_GROUP) 11.sp else 12.sp,
            fontWeight = if (text == BrushLibrary.EMPTY_GROUP) null else FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    }
}

/** Значок папки в строке кисти: положить в группу, убрать из группы или создать новую группу с этой кистью. */
@Composable
internal fun BrushGroupButton(vm: MainViewModel, brushId: String) {
    val groups by vm.brushGroups.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    val mine = groups.groupOf(brushId)
    Box {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).combinedClickableCompat { open = true }, contentAlignment = Alignment.Center) {
            Icon(if (mine != null) Icons.Default.Folder else Icons.Outlined.FolderOutline, L("Группа кисти"), Modifier.size(18.dp),
                tint = if (mine != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (g in groups.groups) DropdownMenuItem(
                text = { Text(g.name, fontWeight = if (g.id == mine?.id) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Folder, null) }, onClick = { open = false; vm.assignBrushGroup(brushId, g.id) })
            if (mine != null) DropdownMenuItem(text = { Text("Убрать из группы") }, leadingIcon = { Icon(Icons.Default.FolderOff, null) },
                onClick = { open = false; vm.assignBrushGroup(brushId, null) })
            DropdownMenuItem(text = { Text("Новая группа…") }, leadingIcon = { Icon(Icons.Default.Add, null) }, onClick = { open = false; create = true })
        }
    }
    if (create) GroupNameDialog("Новая группа кистей", "", onDone = { name -> create = false; vm.addBrushGroup(name, brushId) }, onDismiss = { create = false })
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = this.combinedClickable(onClick = onClick)

@Composable
private fun GroupNameDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it.take(BrushLibrary.MAX_NAME) }, singleLine = true,
                placeholder = { Text("Например: Лайн, Текстуры, Фоны") }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton({ onDone(name) }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}
