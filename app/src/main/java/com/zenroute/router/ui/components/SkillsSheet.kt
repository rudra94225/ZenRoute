package com.zenroute.router.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.core.ExtractedFile
import com.zenroute.router.core.FileExportHelper
import com.zenroute.router.core.InstalledSkill
import com.zenroute.router.core.SkillTokenEstimator
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenExtendedColors
import com.zenroute.router.ui.theme.ZenExtendedIcons
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsManagerSheet(
    installedSkills: List<InstalledSkill>,
    activeSkillIds: List<String>,
    isInstalling: Boolean,
    isCompacting: Boolean,
    canCompactWithAi: Boolean,
    onInstallGitHubUrl: (url: String, autoPlug: Boolean) -> Unit,
    onImportLocalFile: () -> Unit,
    onTogglePlug: (InstalledSkill) -> Unit,
    onCompactSkill: (InstalledSkill) -> Unit,
    onInsertCommand: (String) -> Unit,
    onUninstallSkill: (InstalledSkill) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listMaxHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.44f).dp.coerceIn(220.dp, 420.dp)
    }

    var repoUrl by remember { mutableStateOf("") }
    var expandedSkillId by remember { mutableStateOf<String?>(null) }
    var confirmUninstall by remember { mutableStateOf<InstalledSkill?>(null) }

    val activeSet = remember(activeSkillIds) { activeSkillIds.toSet() }
    val activeTokens = remember(installedSkills, activeSet) {
        installedSkills.filter { it.id in activeSet }.sumOf { it.estimatedTokens }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ZenColors.SurfaceSheet,
        contentColor = ZenColors.TextPrimary,
        shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .background(ZenColors.HairlineTop)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Local Skills & Plugins", style = ZenType.SectionTitle)
                    Text(
                        text = "${installedSkills.size} installed privately • ${activeSet.size} active here (${SkillTokenEstimator.format(activeTokens)})",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceCardHigh)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress(enabled = !isInstalling) { onImportLocalFile() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = ZenIcons.Attach,
                            contentDescription = "Import local skill file",
                            tint = ZenColors.AccentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "File",
                            style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
                        )
                    }
                }
            }

            Text(
                text = "Stored inside private app memory (never in Downloads). Plugged skills stay active in this chat across model switches & 429 failovers; new chats start clean.",
                style = ZenType.Body.copy(fontSize = 12.5.sp, lineHeight = 18.sp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    placeholder = {
                        Text(
                            "github.com/owner/repo or owner/repo",
                            style = ZenType.Body.copy(fontSize = 13.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenColors.AccentMint,
                        unfocusedBorderColor = ZenColors.HairlineMid,
                        focusedTextColor = ZenColors.TextPrimary,
                        unfocusedTextColor = ZenColors.TextPrimary,
                        cursorColor = ZenColors.AccentMint,
                        focusedContainerColor = ZenColors.SurfaceLowest,
                        unfocusedContainerColor = ZenColors.SurfaceLowest
                    ),
                    modifier = Modifier.weight(1f)
                )

                val canInstall = repoUrl.trim().isNotBlank() && !isInstalling
                Box(
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .background(if (canInstall) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                        .tactilePress(enabled = canInstall, confirmHaptic = true) {
                            val target = repoUrl.trim()
                            repoUrl = ""
                            onInstallGitHubUrl(target, true)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isInstalling) {
                        CircularProgressIndicator(
                            color = ZenColors.AccentMint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Install",
                            style = ZenType.MicroLabel.copy(
                                color = if (canInstall) ZenColors.VoidBlack else ZenColors.TextTertiary
                            )
                        )
                    }
                }
            }

            if (installedSkills.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .background(ZenColors.SurfaceLowest)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No skills installed yet",
                        style = ZenType.CardTitle
                    )
                    Text(
                        text = "Paste any GitHub skill repo above, type /install <url> in chat, or tap File to import a local .md / .zip skill privately.",
                        style = ZenType.Body.copy(fontSize = 13.sp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(installedSkills, key = { it.id }) { skill ->
                        val isActive = skill.id in activeSet
                        val isExpanded = expandedSkillId == skill.id
                        val isHeavy = skill.estimatedTokens > 2500

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(if (isActive) ZenColors.AccentMintContainer else ZenColors.SurfaceLowest)
                                .border(
                                    1.dp,
                                    if (isActive) ZenColors.AccentMint.copy(alpha = 0.55f) else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.HeroInnerRadius)
                                )
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isActive) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(ZenColors.AccentMint)
                                            )
                                        }
                                        Text(
                                            text = skill.name,
                                            style = ZenType.CardTitle.copy(
                                                fontSize = 14.5.sp,
                                                color = if (isActive) ZenColors.AccentMint else ZenColors.TextPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Text(
                                        text = "@${skill.id} • ${SkillTokenEstimator.format(skill.estimatedTokens)}" +
                                            (if (skill.commands.isNotEmpty()) " • ${skill.commands.size} cmds" else "") +
                                            (if (skill.references.isNotEmpty()) " • ${skill.references.size} refs" else ""),
                                        style = ZenType.MonoBadge.copy(
                                            fontSize = 11.sp,
                                            color = if (isHeavy) ZenColors.AccentAmber else ZenColors.TextSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .background(if (isActive) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                                        .border(
                                            1.dp,
                                            if (isActive) ZenColors.AccentMint else ZenColors.HairlineTop,
                                            RoundedCornerShape(ConcentricTokens.ChipRadius)
                                        )
                                        .tactilePress(confirmHaptic = true) { onTogglePlug(skill) }
                                        .padding(horizontal = 13.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isActive) "Plugged" else "Plug",
                                        style = ZenType.MicroLabel.copy(
                                            color = if (isActive) ZenColors.VoidBlack else ZenColors.TextPrimary
                                        )
                                    )
                                }
                            }

                            if (skill.description.isNotBlank()) {
                                Text(
                                    text = skill.description,
                                    style = ZenType.Body.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                                    maxLines = if (isExpanded) 5 else 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .background(ZenColors.SurfaceCardHigh)
                                        .tactilePress {
                                            expandedSkillId = if (isExpanded) null else skill.id
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isExpanded) "Hide" else "Inspect",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                                    )
                                }

                                if (canCompactWithAi && skill.estimatedTokens > 350) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 34.dp)
                                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .background(ZenExtendedColors.AccentBlueContainer)
                                            .tactilePress(enabled = !isCompacting) {
                                                onCompactSkill(skill)
                                            }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isCompacting) "Compacting..." else "Compact AI",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ZenColors.AccentCoralContainer)
                                        .tactilePress { confirmUninstall = skill },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ZenExtendedIcons.Trash,
                                        contentDescription = "Uninstall ${skill.name}",
                                        tint = ZenColors.AccentCoral,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            if (isExpanded) {
                                if (skill.commands.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        skill.commands.forEach { cmd ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                                    .background(ZenColors.SurfaceCardHigh)
                                                    .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                                                    .tactilePress {
                                                        onInsertCommand("/${cmd.name} ")
                                                        onDismiss()
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "/${cmd.name}",
                                                    style = ZenType.MonoBadge.copy(
                                                        fontSize = 11.sp,
                                                        color = ZenColors.AccentMint
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                        .background(ZenExtendedColors.SurfaceCodeBlock)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = skill.coreRules.take(700) +
                                            if (skill.coreRules.length > 700) "\n..." else "",
                                        style = ZenType.MonoBadge.copy(
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = ZenColors.TextSecondary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }

    confirmUninstall?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmUninstall = null },
            containerColor = ZenColors.SurfaceSheet,
            titleContentColor = ZenColors.TextPrimary,
            textContentColor = ZenColors.TextSecondary,
            title = { Text("Uninstall ${target.name}?", style = ZenType.SectionTitle) },
            text = {
                Text(
                    "This permanently deletes @${target.id} from private internal app storage and detaches it from every saved chat.",
                    style = ZenType.Body
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUninstallSkill(target)
                        confirmUninstall = null
                    }
                ) {
                    Text("Uninstall", style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmUninstall = null }) {
                    Text("Cancel", style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectFilesSheet(
    files: List<ExtractedFile>,
    onDownloadZip: () -> Unit,
    onShareZip: () -> Unit,
    onDownloadSingle: (ExtractedFile) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listMaxHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.45f).dp.coerceIn(220.dp, 420.dp)
    }
    val totalBytes = remember(files) { files.sumOf { it.bytes.size.toLong() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ZenColors.SurfaceSheet,
        contentColor = ZenColors.TextPrimary,
        shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .background(ZenColors.HairlineTop)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Chat Project Files", style = ZenType.SectionTitle)
                Text(
                    text = "${files.size} files (${FileExportHelper.formatBytes(totalBytes)}) • Preserves exact folder paths in .ZIP",
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = listMaxHeight),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(files, key = { it.relativePath }) { file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                            .background(ZenColors.SurfaceLowest)
                            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ZenExtendedIcons.FileCode,
                            contentDescription = null,
                            tint = ZenColors.AccentMint,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.relativePath,
                                style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.extension.uppercase()} • ${FileExportHelper.formatBytes(file.bytes.size)}",
                                style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ZenColors.SurfaceCardHigh)
                                .tactilePress { onDownloadSingle(file) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ZenExtendedIcons.Download,
                                contentDescription = "Save ${file.filename}",
                                tint = ZenColors.AccentMint,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .background(ZenColors.AccentMint)
                        .tactilePress(confirmHaptic = true) {
                            onDownloadZip()
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ZenExtendedIcons.Download,
                            contentDescription = null,
                            tint = ZenColors.VoidBlack,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Save Project .ZIP",
                            style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .background(ZenColors.SurfaceCardHigh)
                        .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .tactilePress {
                            onShareZip()
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ZenExtendedIcons.Share,
                            contentDescription = null,
                            tint = ZenColors.AccentBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Share",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                        )
                    }
                }
            }
        }
    }
}
