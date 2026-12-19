package com.tally.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tally.app.Bucket
import com.tally.app.Task
import com.tally.app.TaskViewModel
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale

@Composable
private fun Modifier.tap(onClick: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Composable
private fun Rule(thickness: Dp = 1.dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(thickness).background(LocalPalette.current.ink))
}

@Composable
fun HomeScreen(vm: TaskViewModel = viewModel()) {
    val p = LocalPalette.current
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val bucket = vm.bucket

    val inBucket = tasks.filter { it.bucket == bucket }
    val open = inBucket.filter { !it.done }
        .sortedWith(compareByDescending<Task> { it.hot }.thenBy { it.id })
    val done = inBucket.filter { it.done }.sortedBy { it.id }
    val counts = Bucket.entries.associateWith { b -> tasks.count { it.bucket == b && !it.done } }
    val totalOpen = counts.values.sum()

    Column(
        Modifier
            .fillMaxSize()
            .background(p.paper)
            .systemBarsPadding()
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            item { Masthead(totalOpen) }
            item {
                BucketTabs(
                    selected = bucket,
                    counts = counts,
                    onSelect = { vm.bucket = it; vm.expandedId = null },
                )
            }

            if (open.isEmpty() && done.isEmpty()) {
                item { Empty(bucket) }
            }

            items(open, key = { it.id }) { task ->
                TaskRow(
                    task = task,
                    expanded = vm.expandedId == task.id,
                    onExpand = { vm.toggleExpanded(task.id) },
                    onCheck = { vm.toggleDone(task.id) },
                    onHot = { vm.toggleHot(task.id) },
                    onMove = { vm.move(task.id, it) },
                    onDelete = { vm.delete(task.id) },
                    modifier = Modifier.animateItem(),
                )
            }

            if (done.isNotEmpty()) {
                item(key = "done-header") { DoneHeader(onClear = vm::clearDone, modifier = Modifier.animateItem()) }
                items(done, key = { it.id }) { task ->
                    TaskRow(
                        task = task,
                        expanded = vm.expandedId == task.id,
                        onExpand = { vm.toggleExpanded(task.id) },
                        onCheck = { vm.toggleDone(task.id) },
                        onHot = { },
                        onMove = { },
                        onDelete = { vm.delete(task.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        Composer(onAdd = vm::add)
    }
}

/** Shrinks the font until the single line spans the full width. */
@Composable
private fun FitText(text: String, color: Color, family: FontFamily, modifier: Modifier = Modifier) {
    var size by remember(text) { mutableStateOf(320f) }
    var ready by remember(text) { mutableStateOf(false) }
    Text(
        text = text,
        color = color,
        fontFamily = family,
        fontSize = size.sp,
        lineHeight = (size * 0.9f).sp,
        letterSpacing = (-0.02).em,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
        onTextLayout = { r ->
            if (r.didOverflowWidth && size > 12f) size *= 0.94f else ready = true
        },
        modifier = modifier.drawWithContent { if (ready) drawContent() },
    )
}

@Composable
private fun Masthead(open: Int) {
    val p = LocalPalette.current
    val today = remember { LocalDate.now() }
    val weekday = today.dayOfWeek.getDisplayName(DateStyle.FULL, Locale.getDefault())
    val month = today.month.getDisplayName(DateStyle.FULL, Locale.getDefault())

    Column(Modifier.padding(top = 8.dp)) {
        FitText(weekday, p.ink, Type.Condensed, Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                "${today.dayOfMonth} $month ${today.year}",
                color = p.ink, fontFamily = Type.Serif, fontStyle = FontStyle.Italic, fontSize = 26.sp,
            )
            Text(
                if (open == 0) "All clear" else "$open open",
                color = p.signal, fontFamily = Type.Serif, fontStyle = FontStyle.Italic, fontSize = 26.sp,
            )
        }
        Rule(4.dp)
    }
}

@Composable
private fun BucketTabs(selected: Bucket, counts: Map<Bucket, Int>, onSelect: (Bucket) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Bucket.entries.forEach { b ->
            val on = b == selected
            val color by animateColorAsState(if (on) p.ink else p.mute, label = "tab")
            Row(
                Modifier
                    .tap { onSelect(b) }
                    .drawBehind {
                        if (on) drawRect(p.ink, Offset(0f, size.height - 3.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()))
                    }
                    .padding(bottom = 6.dp),
            ) {
                Text(b.label, color = color, fontFamily = Type.Serif, fontSize = 38.sp, lineHeight = 42.sp)
                val n = counts[b] ?: 0
                if (n > 0) {
                    Text(
                        "$n", color = p.signal, fontFamily = Type.Grotesk, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 3.dp, top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Empty(bucket: Bucket) {
    val p = LocalPalette.current
    val line = when (bucket) {
        Bucket.Today -> "Nothing due today."
        Bucket.Soon -> "Nothing coming up."
        Bucket.Someday -> "Someday is empty."
    }
    Column(Modifier.padding(top = 48.dp, bottom = 24.dp)) {
        Text(line, color = p.ink, fontFamily = Type.Serif, fontStyle = FontStyle.Italic, fontSize = 44.sp, lineHeight = 46.sp)
        Text(
            "Write one below.", color = p.mute, fontFamily = Type.Serif, fontSize = 26.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun Check(done: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (done) p.signal else Color.Transparent, label = "fill")
    val edge by animateColorAsState(if (done) p.signal else p.ink, label = "edge")
    Box(Modifier.size(44.dp).tap(onClick), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(24.dp)
                .background(fill)
                .border(2.dp, edge)
        ) {
            if (done) {
                val w = 3.dp.toPx()
                drawLine(Color.White, Offset(size.width * .22f, size.height * .52f), Offset(size.width * .42f, size.height * .74f), w)
                drawLine(Color.White, Offset(size.width * .42f, size.height * .74f), Offset(size.width * .80f, size.height * .28f), w)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRow(
    task: Task,
    expanded: Boolean,
    onExpand: () -> Unit,
    onCheck: () -> Unit,
    onHot: () -> Unit,
    onMove: (Bucket) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val titleColor by animateColorAsState(
        when {
            task.done -> p.mute
            task.hot -> p.signal
            else -> p.ink
        },
        label = "title",
    )
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
            Check(task.done, onCheck)
            Spacer(Modifier.width(12.dp))
            Text(
                task.title,
                color = titleColor,
                fontFamily = Type.Serif,
                fontSize = 30.sp,
                lineHeight = 33.sp,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                modifier = Modifier.weight(1f).padding(top = 6.dp, bottom = 12.dp).tap(onExpand),
            )
        }
        AnimatedVisibility(expanded) {
            FlowRow(
                Modifier.padding(start = 56.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!task.done) {
                    ActionText(if (task.hot) "Not hot" else "Make hot", onClick = onHot)
                    Bucket.entries.filter { it != task.bucket }.forEach { b ->
                        ActionText("To ${b.label}") { onMove(b) }
                    }
                }
                ActionText("Delete", color = p.signal, onClick = onDelete)
            }
        }
        Rule(1.dp)
    }
}

@Composable
private fun ActionText(label: String, color: Color = LocalPalette.current.ink, onClick: () -> Unit) {
    Text(
        label,
        color = color,
        fontFamily = Type.Serif,
        fontStyle = FontStyle.Italic,
        fontSize = 22.sp,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier.tap(onClick).padding(vertical = 6.dp),
    )
}

@Composable
private fun DoneHeader(onClear: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(modifier.padding(top = 32.dp)) {
        Rule(4.dp)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Done", color = p.ink, fontFamily = Type.Serif, fontStyle = FontStyle.Italic, fontSize = 26.sp)
            Text(
                "Clear", color = p.ink, fontFamily = Type.Grotesk, fontSize = 15.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.tap(onClear).padding(8.dp),
            )
        }
    }
}

@Composable
private fun Composer(onAdd: (String) -> Unit) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    val ready = text.isNotBlank()
    val submit = {
        if (ready) {
            onAdd(text.trim())
            text = ""
        }
    }
    Column(Modifier.background(p.paper)) {
        Rule(4.dp)
        Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = Type.Serif, fontSize = 30.sp, color = p.ink),
                cursorBrush = SolidColor(p.signal),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f).padding(start = 20.dp, end = 12.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text(
                                "Write it down.", color = p.mute, fontFamily = Type.Serif,
                                fontStyle = FontStyle.Italic, fontSize = 30.sp, maxLines = 1,
                            )
                        }
                        inner()
                    }
                },
            )
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(96.dp)
                    .background(if (ready) p.ink else p.mute)
                    .tap { submit() },
                contentAlignment = Alignment.Center,
            ) {
                Text("Add", color = p.paper, fontFamily = Type.Condensed, fontSize = 32.sp, letterSpacing = (-0.01).em)
            }
        }
    }
}
