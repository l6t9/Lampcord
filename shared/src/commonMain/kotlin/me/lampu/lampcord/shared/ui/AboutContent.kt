@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package me.lampu.lampcord.shared.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.logo

enum class AboutContributorRole { CREATOR, MAIN_DEVELOPER, CONTRIBUTOR }

enum class AboutAvatarShape {
    COOKIE_6_SIDED, COOKIE_9_SIDED, COOKIE_12_SIDED, SUNNY, CLOVER_4_LEAF
}

data class AboutContributor(
    val name: String,
    val role: AboutContributorRole,
    val githubHandle: String? = null,
    val websiteUrl: String? = null,
    val sponsorUrl: String? = null,
    val avatarShape: AboutAvatarShape = AboutAvatarShape.COOKIE_9_SIDED,
) {
    val avatarUrl: String = githubHandle?.let { "https://github.com/$it.png" } ?: ""
    val githubUrl: String? = githubHandle?.let { "https://github.com/$it" }
}

object AboutContributors {
    val lead = AboutContributor(
        name = "Lamp",
        role = AboutContributorRole.CREATOR,
        githubHandle = "l6t9",
        websiteUrl = "https://lamp.delivery",
        sponsorUrl = "https://github.com/sponsors/l6t9",
        avatarShape = AboutAvatarShape.COOKIE_9_SIDED,
    )
    val contributors = listOf(
        AboutContributor(name = "brbfr", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "brb-fr", avatarShape = AboutAvatarShape.COOKIE_6_SIDED),
        AboutContributor(name = "dim-ghub", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "dim-ghub", avatarShape = AboutAvatarShape.SUNNY),
        AboutContributor(name = "dino", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "dinocdx", avatarShape = AboutAvatarShape.COOKIE_12_SIDED),
        AboutContributor(name = "Importantamigo", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "Importantamigo", avatarShape = AboutAvatarShape.CLOVER_4_LEAF),
        AboutContributor(name = "Juniper", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "juni-purr", avatarShape = AboutAvatarShape.COOKIE_9_SIDED),
        AboutContributor(name = "Kofhisho", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "secp192k1", avatarShape = AboutAvatarShape.COOKIE_6_SIDED),
        AboutContributor(name = "NotKwei", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "notkwei", avatarShape = AboutAvatarShape.COOKIE_9_SIDED),
        AboutContributor(name = "nyxiereal", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "nyxiereal", avatarShape = AboutAvatarShape.SUNNY),
        AboutContributor(name = "resucutie", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "resucutie", avatarShape = AboutAvatarShape.CLOVER_4_LEAF),
        AboutContributor(name = "yutaplug", role = AboutContributorRole.CONTRIBUTOR, githubHandle = "yutaplug", avatarShape = AboutAvatarShape.COOKIE_12_SIDED),
    )
    val all = listOf(lead) + contributors
}

@Composable
fun AboutContent(
    version: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDevtoolsUnlocked: () -> Unit = {},
) {
    var selectedContributor by remember { mutableStateOf<AboutContributor?>(null) }
    var logoClickCount by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    val onLogoClick: () -> Unit = {
        if (Settings.shared.devtoolsUnlocked) {
            scope.launch { snackbarHostState.showSnackbar("DevTools already enabled") }
        } else {
            val remaining = DEVTOOLS_TAP_COUNT - (++logoClickCount)
            if (remaining <= 0) {
                logoClickCount = 0
                Settings.shared.devtoolsUnlocked = true
                onDevtoolsUnlocked()
                scope.launch { snackbarHostState.showSnackbar("DevTools enabled. Find it below About.") }
            } else if (remaining <= 3) {
                scope.launch { snackbarHostState.showSnackbar("$remaining more taps to enable DevTools") }
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppHeaderCard(version = version, colorScheme = colorScheme, onLogoClick = onLogoClick)

            CommunitySection(onOpenUrl = onOpenUrl)

            CollaboratorsList(
                contributors = listOf(AboutContributors.lead),
                title = "Creator",
                avatarSize = 64.dp,
                colorScheme = colorScheme,
                onContributorClick = { selectedContributor = it },
            )

            if (AboutContributors.contributors.isNotEmpty()) {
                CollaboratorsList(
                    contributors = AboutContributors.contributors,
                    title = "Contributors",
                    avatarSize = 48.dp,
                    colorScheme = colorScheme,
                    onContributorClick = { selectedContributor = it },
                )
            }

            Text(
                text = "Lampcord is open source software licensed under GPL-3.0.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { onOpenUrl("https://github.com/l6t9/lampcord/blob/main/LICENSE") }
                    .padding(16.dp),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }

    selectedContributor?.let { contributor ->
        AuthorInfoSheet(
            contributor = contributor,
            onDismiss = { selectedContributor = null },
            onOpenUrl = onOpenUrl,
        )
    }
}

@Composable
private fun AppHeaderCard(
    version: String,
    colorScheme: androidx.compose.material3.ColorScheme,
    onLogoClick: () -> Unit,
) {
    val logo = painterResource(Res.drawable.logo)
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .logoStripes(logo, colorScheme.primary.copy(alpha = 0.08f))
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            Surface(
                onClick = onLogoClick,
                shape = RoundedCornerShape(28.dp),
                color = colorScheme.primaryContainer,
                modifier = Modifier.size(112.dp),
            ) {
                Image(
                    painter = logo,
                    contentDescription = "Lampcord",
                    colorFilter = ColorFilter.tint(colorScheme.onPrimaryContainer, BlendMode.SrcIn),
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Lampcord",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InfoBadge(version, colorScheme.surfaceContainerHighest, colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun Modifier.logoStripes(
    logo: Painter,
    tint: Color,
): Modifier = drawWithCache {
    val iconSize = 20.dp.toPx()
    val columnSpacing = 36.dp.toPx()
    val rowSpacing = 56.dp.toPx()
    val colorFilter = ColorFilter.tint(tint, BlendMode.SrcIn)
    val reach = size.width + size.height
    onDrawBehind {
        clipRect {
            rotate(-45f) {
                var row = 0
                var y = center.y - reach
                while (y < center.y + reach) {
                    var x = center.x - reach + if (row % 2 == 0) 0f else columnSpacing / 2
                    while (x < center.x + reach) {
                        translate(x, y) {
                            with(logo) { draw(Size(iconSize, iconSize), colorFilter = colorFilter) }
                        }
                        x += columnSpacing
                    }
                    y += rowSpacing
                    row++
                }
            }
        }
    }
}

@Composable
private fun CommunitySection(onOpenUrl: (String) -> Unit) {
    val links = listOf(
        Triple("Discord", "https://discord.gg/uHXJJzxSD8", Icons.Brand.Discord()),
        Triple("GitHub", "https://github.com/l6t9/lampcord", Icons.Brand.Github()),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        links.forEach { (label, url, icon) ->
            Surface(
                modifier = Modifier.weight(1f).clickableCursor { onOpenUrl(url) },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun InfoBadge(label: String, containerColor: Color, contentColor: Color) {
    Surface(shape = RoundedCornerShape(20.dp), color = containerColor, contentColor = contentColor) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun CollaboratorsList(
    contributors: List<AboutContributor>,
    title: String,
    avatarSize: Dp,
    colorScheme: androidx.compose.material3.ColorScheme,
    onContributorClick: (AboutContributor) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp).semantics { heading() },
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            contributors.forEachIndexed { index, contributor ->
                val shape = RoundedCornerShape(
                    topStart = if (index == 0) 20.dp else 5.dp,
                    topEnd = if (index == 0) 20.dp else 5.dp,
                    bottomStart = if (index == contributors.lastIndex) 20.dp else 5.dp,
                    bottomEnd = if (index == contributors.lastIndex) 20.dp else 5.dp,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = shape,
                    color = colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onContributorClick(contributor) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ContributorAvatar(contributor, avatarSize)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contributor.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(roleLabel(contributor.role), style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ChevronRight(), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributorAvatar(contributor: AboutContributor, size: Dp) {
    val shape: Shape = when (contributor.avatarShape) {
        AboutAvatarShape.COOKIE_6_SIDED -> MaterialShapes.Cookie6Sided.toShape()
        AboutAvatarShape.COOKIE_9_SIDED -> MaterialShapes.Cookie9Sided.toShape()
        AboutAvatarShape.COOKIE_12_SIDED -> MaterialShapes.Cookie12Sided.toShape()
        AboutAvatarShape.SUNNY -> MaterialShapes.Sunny.toShape()
        AboutAvatarShape.CLOVER_4_LEAF -> MaterialShapes.Clover4Leaf.toShape()
    }
    Surface(modifier = Modifier.size(size), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest, tonalElevation = 4.dp) {
        AsyncImage(
            model = contributor.avatarUrl,
            contentDescription = contributor.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            shape = shape,
        )
    }
}

@Composable
private fun AuthorInfoSheet(contributor: AboutContributor, onDismiss: () -> Unit, onOpenUrl: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ContributorAvatar(contributor, 72.dp)
                Column(Modifier.weight(1f)) {
                    Text(contributor.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(roleLabel(contributor.role), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            contributor.websiteUrl?.let { url ->
                SheetAction("Open Website", Icons.Rounded.Language(), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) { onOpenUrl(url) }
            }
            contributor.githubUrl?.let { url ->
                SheetAction("Open GitHub Profile", Icons.Brand.Github(), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) { onOpenUrl(url) }
            }
            contributor.sponsorUrl?.let { url ->
                SheetAction("Sponsor", Icons.Filled.Favorite(), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) { onOpenUrl(url) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, container: Color, content: Color, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, color = container) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = content, fontWeight = FontWeight.Medium)
        }
    }
}

private fun roleLabel(role: AboutContributorRole): String = when (role) {
    AboutContributorRole.CREATOR -> "Creator"
    AboutContributorRole.MAIN_DEVELOPER -> "Main Developer"
    AboutContributorRole.CONTRIBUTOR -> "Contributor"
}

private const val DEVTOOLS_TAP_COUNT = 7
