package com.lingofloat.app

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lingofloat.app.data.LingoPreferences
import com.lingofloat.app.data.StyleCategory
import com.lingofloat.app.data.WritingStyle

private object LingoColors {
    val Canvas = Color(0xFFFAF9F5)
    val SurfaceSoft = Color(0xFFF5F0E8)
    val SurfaceCard = Color(0xFFEFE9DE)
    val SurfaceStrong = Color(0xFFE8E0D2)
    val Hairline = Color(0xFFE6DFD8)
    val HairlineSoft = Color(0xFFEBE6DF)
    val Ink = Color(0xFF141413)
    val Body = Color(0xFF3D3D3A)
    val Muted = Color(0xFF6C6A64)
    val MutedSoft = Color(0xFF8E8B82)
    val Primary = Color(0xFF4F46E5)
    val PrimarySoft = Color(0xFFE0E7FF)
    val OnPrimary = Color(0xFFFFFFFF)
    val Success = Color(0xFF5DB872)
}

private enum class MainTab { HOME, STYLE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            LingoFloatTheme {
                LingoFloatApp()
            }
        }
    }
}

@Composable
private fun LingoFloatTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = LingoColors.Primary,
        onPrimary = LingoColors.OnPrimary,
        background = LingoColors.Canvas,
        onBackground = LingoColors.Ink,
        surface = LingoColors.SurfaceSoft,
        onSurface = LingoColors.Ink,
        surfaceVariant = LingoColors.SurfaceCard,
        onSurfaceVariant = LingoColors.Muted,
        outline = LingoColors.Hairline
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun LingoFloatApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { LingoPreferences(context) }

    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var showSettings by remember { mutableStateOf(false) }

    var defaultStyle by remember { mutableStateOf(prefs.defaultStyle) }
    var selectedCategory by remember { mutableStateOf(prefs.defaultStyle.category) }
    var wordsImproved by remember { mutableIntStateOf(prefs.wordsImprovedCount) }
    var improvementsCount by remember { mutableIntStateOf(prefs.improvementsCount) }

    DisposableEffect(lifecycleOwner, prefs) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                wordsImproved = prefs.wordsImprovedCount
                improvementsCount = prefs.improvementsCount
                defaultStyle = prefs.defaultStyle
            }
        }
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            wordsImproved = prefs.wordsImprovedCount
            improvementsCount = prefs.improvementsCount
            defaultStyle = prefs.defaultStyle
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        prefs.registerListener(prefListener)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            prefs.unregisterListener(prefListener)
        }
    }

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    if (showSettings) {
        SettingsScreen(
            defaultStyle = defaultStyle,
            wordsImproved = wordsImproved,
            onBack = { showSettings = false },
            onOpenStyle = {
                selectedCategory = defaultStyle.category
                activeTab = MainTab.STYLE
                showSettings = false
            },
            onResetStats = {
                prefs.resetStats()
                wordsImproved = 0
                improvementsCount = 0
            }
        )
        return
    }

    Scaffold(
        containerColor = LingoColors.Canvas,
        topBar = {
            EditorialTopBar(onOpenSettings = { showSettings = true })
        },
        bottomBar = {
            EditorialBottomBar(
                activeTab = activeTab,
                onSelectTab = { activeTab = it }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            when (activeTab) {
                MainTab.HOME -> HomeTabContent(
                    wordsImproved = wordsImproved,
                    improvementsCount = improvementsCount,
                    defaultStyle = defaultStyle,
                    onOpenStyleTab = {
                        selectedCategory = defaultStyle.category
                        activeTab = MainTab.STYLE
                    }
                )

                MainTab.STYLE -> StyleTabContent(
                    selectedCategory = selectedCategory,
                    selectedStyle = defaultStyle,
                    onSelectCategory = { selectedCategory = it },
                    onSelectStyle = { style ->
                        defaultStyle = style
                        prefs.defaultStyle = style
                    }
                )
            }
        }
    }
}

@Composable
private fun EditorialTopBar(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(LingoColors.Canvas)
            .statusBarsPadding()
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onOpenSettings) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = "Settings",
                tint = LingoColors.Ink
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LingoColors.Primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = LingoColors.OnPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = "LingoFloat",
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = LingoColors.Ink,
                letterSpacing = (-0.3).sp
            )
        }

        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(LingoColors.Success)
        )
    }
}

@Composable
private fun EditorialBottomBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    Column(
        modifier = Modifier
            .background(LingoColors.Canvas)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = LingoColors.HairlineSoft, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                label = "Home",
                icon = Icons.Rounded.Home,
                selected = activeTab == MainTab.HOME,
                onClick = { onSelectTab(MainTab.HOME) }
            )
            BottomNavItem(
                label = "Style",
                icon = Icons.Rounded.TextFields,
                selected = activeTab == MainTab.STYLE,
                onClick = { onSelectTab(MainTab.STYLE) }
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) LingoColors.Primary else LingoColors.MutedSoft
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) LingoColors.Ink else LingoColors.MutedSoft
        )
    }
}

@Composable
private fun HomeTabContent(
    wordsImproved: Int,
    improvementsCount: Int,
    defaultStyle: WritingStyle,
    onOpenStyleTab: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LingoColors.SurfaceSoft,
        border = BorderStroke(1.dp, LingoColors.Hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (wordsImproved == 1) "1 word" else "$wordsImproved words",
                fontFamily = FontFamily.Serif,
                fontSize = 38.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = (-1.0).sp,
                color = LingoColors.Ink,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (improvementsCount > 0) {
                    "improved across $improvementsCount quick fixes"
                } else {
                    "improved so far · works alongside Gboard"
                },
                fontSize = 14.sp,
                color = LingoColors.Muted,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(LingoColors.PrimarySoft)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Ready in text selection menu · No permissions needed",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = LingoColors.Primary
                )
            }
        }
    }

    SectionHeader("HOW TO USE")
    GroupedCard {
        StepRow(
            number = "1",
            title = "Type in any app",
            subtitle = "Use Gboard as usual in WhatsApp, Gmail, or Telegram"
        )
        HorizontalDivider(color = LingoColors.HairlineSoft, thickness = 1.dp)
        StepRow(
            number = "2",
            title = "Select text and tap LingoFloat",
            subtitle = "Choose LingoFloat from the Cut / Copy / Paste menu"
        )
        HorizontalDivider(color = LingoColors.HairlineSoft, thickness = 1.dp)
        StepRow(
            number = "3",
            title = "Replaced automatically",
            subtitle = "Your selected sentence is rewritten directly in the box"
        )
    }

    SectionHeader("ACTIVE TONE")
    GroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenStyleTab)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = defaultStyle.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = LingoColors.Ink
                )
                Text(
                    text = defaultStyle.subtitle,
                    fontSize = 13.sp,
                    color = LingoColors.Muted
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Choose style",
                tint = LingoColors.Muted
            )
        }
    }
}

@Composable
private fun StyleTabContent(
    selectedCategory: StyleCategory,
    selectedStyle: WritingStyle,
    onSelectCategory: (StyleCategory) -> Unit,
    onSelectStyle: (WritingStyle) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(LingoColors.Canvas)
            .border(1.dp, LingoColors.Hairline, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StyleCategory.entries.forEach { category ->
            val isSelected = category == selectedCategory
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isSelected) LingoColors.SurfaceStrong else Color.Transparent)
                    .clickable { onSelectCategory(category) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = category.label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) LingoColors.Ink else LingoColors.Muted
                )
            }
        }
    }

    Text(
        text = "Applied automatically whenever you tap LingoFloat in the text menu",
        fontSize = 13.sp,
        color = LingoColors.Muted
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = LingoColors.SurfaceSoft,
        border = BorderStroke(1.dp, LingoColors.Hairline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = selectedStyle.label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LingoColors.Ink
                    )
                    Text(
                        text = selectedStyle.subtitle,
                        fontSize = 13.sp,
                        color = LingoColors.Muted
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(LingoColors.PrimarySoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Active",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LingoColors.Primary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LingoColors.SurfaceCard)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(LingoColors.PrimarySoft),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedStyle.label.take(1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LingoColors.Primary
                    )
                }
                Text(
                    text = selectedStyle.sampleOutput,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = LingoColors.Body
                )
            }
        }
    }

    SectionHeader("${selectedCategory.label.uppercase()} TONES")
    val stylesInCat = remember(selectedCategory) { WritingStyle.forCategory(selectedCategory) }
    GroupedCard {
        stylesInCat.forEachIndexed { index, style ->
            val isActive = style == selectedStyle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectStyle(style) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = style.label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = LingoColors.Ink
                    )
                    Text(
                        text = style.subtitle,
                        fontSize = 13.sp,
                        color = LingoColors.Muted
                    )
                }
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(LingoColors.Primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = LingoColors.OnPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            if (index < stylesInCat.lastIndex) {
                HorizontalDivider(color = LingoColors.HairlineSoft, thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    defaultStyle: WritingStyle,
    wordsImproved: Int,
    onBack: () -> Unit,
    onOpenStyle: () -> Unit,
    onResetStats: () -> Unit
) {
    Scaffold(
        containerColor = LingoColors.Canvas,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LingoColors.Canvas)
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = LingoColors.Ink
                    )
                }
                Text(
                    text = "Settings",
                    modifier = Modifier.weight(1f).padding(end = 40.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = LingoColors.Ink
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SectionHeader("GENERAL")
            GroupedCard {
                SettingsRow(
                    title = "Writing Tone",
                    subtitle = defaultStyle.label,
                    onClick = onOpenStyle
                )
            }

            SectionHeader("DATA & PRIVACY")
            GroupedCard {
                StaticPrivacyRow(
                    title = "Selected text only",
                    subtitle = "Only the text you select and send to LingoFloat is processed",
                    badge = "Active"
                )
                HorizontalDivider(color = LingoColors.HairlineSoft, thickness = 1.dp)
                StaticPrivacyRow(
                    title = "No background access",
                    subtitle = "Uses Android text selection instead of Accessibility or overlays",
                    badge = "Protected"
                )
                HorizontalDivider(color = LingoColors.HairlineSoft, thickness = 1.dp)
                SettingsRow(
                    title = "Clear local word counter",
                    subtitle = "$wordsImproved words counted locally (no messages stored)",
                    onClick = onResetStats
                )
            }

            Text(
                text = "APP VERSION 1.0.0",
                fontSize = 12.sp,
                color = LingoColors.MutedSoft,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = LingoColors.Muted,
        letterSpacing = 0.8.sp
    )
}

@Composable
private fun GroupedCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = LingoColors.SurfaceSoft,
        border = BorderStroke(1.dp, LingoColors.Hairline)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun StepRow(
    number: String,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(LingoColors.PrimarySoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = LingoColors.Primary
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = LingoColors.Ink
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = LingoColors.Muted
            )
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = LingoColors.Ink
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = LingoColors.Muted
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = LingoColors.Muted
        )
    }
}

@Composable
private fun StaticPrivacyRow(
    title: String,
    subtitle: String,
    badge: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = LingoColors.Ink
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = LingoColors.Muted
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(LingoColors.PrimarySoft)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = badge,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = LingoColors.Primary
            )
        }
    }
}
