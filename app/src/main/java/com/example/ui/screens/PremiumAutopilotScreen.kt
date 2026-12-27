package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AutopilotStep
import com.example.ui.theme.CelenaGold
import com.example.ui.theme.CelenaGoldAmber
import com.example.ui.theme.CelenaGoldBorder
import com.example.ui.theme.CelenaGoldTint
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.EmeraldDone
import com.example.ui.theme.EmeraldDoneBg
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianDrawer
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun PremiumAutopilotScreen(
    steps: List<AutopilotStep>,
    isGenerating: Boolean,
    autopilotError: String?,
    onGeneratePlan: (String, () -> Unit) -> Unit,
    onApproveStep: (String) -> Unit,
    onDeleteStep: (String) -> Unit,
    onBackToChat: () -> Unit
) {
    var goalDraft by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Luxury Premium Card
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = ObsidianDrawer,
                border = BorderStroke(1.dp, CelenaGoldBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Box(
                    modifier = Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(
                                CelenaGoldAmber.copy(alpha = 0.22f),
                                ObsidianDrawer
                            )
                        )
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.premium_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = CelenaGold
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = stringResource(R.string.premium_price),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.premium_unit),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.premium_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianSurface.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = CelenaGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.premium_billing_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onBackToChat,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.premium_back_chat),
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Pillar grid
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillarCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "INTELLIGENCE",
                        subtitle = "Raisonnement Gemini, code, images et PDF.",
                        modifier = Modifier.weight(1f)
                    )
                    PillarCard(
                        icon = Icons.Rounded.Psychology,
                        title = "MEMORY",
                        subtitle = "Souvenirs persistants isolés par compte.",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillarCard(
                        icon = Icons.Rounded.WorkspacePremium,
                        title = "EXECUTIVE",
                        subtitle = "Plans de travail et synthèse stratégique.",
                        modifier = Modifier.weight(1f)
                    )
                    PillarCard(
                        icon = Icons.Rounded.RocketLaunch,
                        title = "AUTOPILOT",
                        subtitle = "Exécution multi-étapes avec validation.",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Autopilot planner card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ObsidianDrawer,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.autopilot_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = CelenaGold
                    )
                    Text(
                        text = stringResource(R.string.autopilot_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = goalDraft,
                            onValueChange = { goalDraft = it },
                            placeholder = { Text(stringResource(R.string.autopilot_hint), style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianSurface,
                                unfocusedContainerColor = ObsidianSurface,
                                focusedBorderColor = CelenaGold,
                                unfocusedBorderColor = HairlineBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("autopilot_goal_input")
                        )

                        Button(
                            onClick = {
                                onGeneratePlan(goalDraft) { goalDraft = "" }
                            },
                            enabled = !isGenerating && goalDraft.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CelenaGold,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("autopilot_plan_button")
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.autopilot_plan),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (!autopilotError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = autopilotError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (steps.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.autopilot_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 24.dp, horizontal = 24.dp)
                )
            }
        } else {
            items(steps, key = { it.id }) { step ->
                val isDone = step.status == "done"
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianDrawer,
                    border = BorderStroke(
                        1.dp,
                        if (isDone) EmeraldDone.copy(alpha = 0.35f) else HairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.goal.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CelenaGold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                if (step.detail.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = step.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteStep(step.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = DangerRedSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDone) EmeraldDoneBg else CelenaGoldTint
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isDone) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldDone,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(if (isDone) R.string.autopilot_done else R.string.autopilot_pending),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDone) EmeraldDone else CelenaGold
                                    )
                                }
                            }

                            if (!isDone) {
                                Button(
                                    onClick = { onApproveStep(step.id) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CelenaGold,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("approve_step_${step.id}")
                                ) {
                                    Text(
                                        text = stringResource(R.string.autopilot_approve),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillarCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianDrawer,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CelenaGoldTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CelenaGold,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = CelenaGold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
