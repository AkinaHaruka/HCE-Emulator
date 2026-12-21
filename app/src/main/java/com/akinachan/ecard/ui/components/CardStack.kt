package com.akinachan.ecard.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.akinachan.ecard.R
import com.akinachan.ecard.model.HceCard

private val cardGradients = listOf(
    listOf(Color(0xff184b61), Color(0xff397b82), Color(0xff91b7ac)),
    listOf(Color(0xff2c3e50), Color(0xff4a69bd), Color(0xff82ccdd)),
    listOf(Color(0xff3b2f63), Color(0xff6c5ce7), Color(0xffa29bfe)),
    listOf(Color(0xff1e4d2b), Color(0xff3b7a57), Color(0xff8fbc8f))
)

/**
 * Unified animated stage holding the contactless hero and all cards under stable keys so
 * transitioning between Selection and Tap states glides the tapped card upward and the
 * remaining cards downward into the bottom dock.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WalletCardStage(
    cards: List<HceCard>,
    defaultId: String?,
    focusedCardId: String?,
    menuCardId: String?,
    hideCardName: Boolean,
    showTapSuccess: Boolean,
    tapEventKey: Long,
    error: String?,
    onCardClick: (HceCard) -> Unit,
    onCardLongClick: (HceCard) -> Unit,
    onDismissMenu: () -> Unit,
    onExitTapMode: () -> Unit,
    cardMenu: @Composable (card: HceCard, expanded: Boolean, onDismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultCard = cards.find { it.id == defaultId } ?: cards.firstOrNull() ?: return
    val focusedCard = focusedCardId?.let { id -> cards.find { it.id == id } }
    val isTapMode = focusedCard != null

    val selectionUnselected = cards.filter { it.id != defaultCard.id }
    val otherCards = if (focusedCard != null) cards.filter { it.id != focusedCard.id } else emptyList()

    val horizontalPad = 20.dp
    val peekStep = 56.dp
    val selectionTop = 12.dp
    val heroHeight = 188.dp
    val focusedCardTop = heroHeight + 16.dp
    val dockHeight = 92.dp

    val cardSpringDp = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMediumLow
    )
    val cardSpringFloat = spring<Float>(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMediumLow
    )

    val heroAlpha by animateFloatAsState(
        targetValue = if (isTapMode) 1f else 0f,
        animationSpec = tween(durationMillis = if (isTapMode) 260 else 160),
        label = "heroAlpha"
    )
    val heroOffsetY by animateDpAsState(
        targetValue = if (isTapMode) 0.dp else (-24).dp,
        animationSpec = cardSpringDp,
        label = "heroOffsetY"
    )

    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val viewportHeight = maxHeight
        val cardWidth = (maxWidth - horizontalPad * 2).coerceAtLeast(1.dp)
        val cardHeight = cardWidth / 1.586f

        val selectionContentHeight = selectionTop + peekStep * selectionUnselected.size + cardHeight + 96.dp
        val stageHeight = if (isTapMode) viewportHeight else maxOf(viewportHeight, selectionContentHeight)
        val dockTop = (viewportHeight - dockHeight + 8.dp)
            .coerceAtLeast(focusedCardTop + cardHeight + 24.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!isTapMode) Modifier.verticalScroll(scrollState) else Modifier)
                .height(stageHeight)
        ) {
            if (heroAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .offset(y = heroOffsetY)
                        .alpha(heroAlpha),
                    contentAlignment = Alignment.Center
                ) {
                    ContactlessStatusHero(
                        success = showTapSuccess,
                        tapEventKey = tapEventKey
                    )
                }
            }

            cards.forEachIndexed { originalIndex, card ->
                key(card.id) {
                    val targetOffsetY: androidx.compose.ui.unit.Dp
                    val targetScale: Float
                    val targetElevation: androidx.compose.ui.unit.Dp
                    val targetZIndex: Float

                    if (focusedCard == null) {
                        val isTop = card.id == defaultCard.id
                        val stackIndex = if (isTop) -1 else selectionUnselected.indexOfFirst { it.id == card.id }
                        targetOffsetY = selectionTop + if (isTop) {
                            peekStep * selectionUnselected.size
                        } else {
                            peekStep * stackIndex
                        }
                        targetScale = if (isTop) {
                            1f
                        } else {
                            (1f - (selectionUnselected.size - stackIndex) * 0.025f).coerceAtLeast(0.90f)
                        }
                        targetElevation = if (isTop) 12.dp else (2 + stackIndex * 2).dp
                        targetZIndex = if (isTop) (cards.size + 1).toFloat() else stackIndex.toFloat()
                    } else if (card.id == focusedCard.id) {
                        targetOffsetY = focusedCardTop
                        targetScale = 1f
                        targetElevation = 12.dp
                        targetZIndex = (cards.size + 2).toFloat()
                    } else {
                        val dockIndex = otherCards.indexOfFirst { it.id == card.id }
                        val hiddenCount = (otherCards.size - 3).coerceAtLeast(0)
                        val visibleCount = minOf(otherCards.size, 3)
                        val visibleIdx = (dockIndex - hiddenCount).coerceAtLeast(0)
                        val depth = (visibleCount - 1 - visibleIdx).coerceAtLeast(0)
                        targetOffsetY = dockTop + 16.dp * visibleIdx
                        targetScale = (1f - depth * 0.03f).coerceAtLeast(0.92f)
                        targetElevation = (2 + visibleIdx * 2).dp
                        targetZIndex = visibleIdx.toFloat()
                    }

                    val offsetY by animateDpAsState(targetOffsetY, cardSpringDp, label = "cardOffsetY")
                    val scale by animateFloatAsState(targetScale, cardSpringFloat, label = "cardScale")
                    val elevation by animateDpAsState(targetElevation, cardSpringDp, label = "cardElevation")

                    val interactionModifier = if (isTapMode) {
                        if (card.id != focusedCard?.id) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onExitTapMode
                            )
                        } else {
                            Modifier
                        }
                    } else {
                        Modifier.combinedClickable(
                            onClick = { onCardClick(card) },
                            onLongClick = { onCardLongClick(card) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad)
                            .zIndex(targetZIndex)
                            .offset(y = offsetY)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    shadowElevation = elevation.toPx()
                                    shape = RoundedCornerShape(24.dp)
                                    clip = true
                                }
                                .then(interactionModifier)
                        ) {
                            HceCardFace(
                                card = card,
                                colorIndex = originalIndex,
                                hideCardName = hideCardName,
                                modifier = Modifier.fillMaxWidth().height(cardHeight)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 44.dp, end = 12.dp)
                        ) {
                            cardMenu(card, menuCardId == card.id, onDismissMenu)
                        }
                    }
                }
            }

            if (focusedCard != null) {
                val hasWarnings = focusedCard.unavailable.isNotEmpty() ||
                    focusedCard.files.any { it.readStatus == 0x6281 } ||
                    error != null
                if (hasWarnings) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad)
                            .offset(y = focusedCardTop + cardHeight + 16.dp)
                            .zIndex((cards.size + 3).toFloat()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (focusedCard.unavailable.isNotEmpty()) {
                            Text(
                                stringResource(
                                    R.string.home_unread_files,
                                    focusedCard.unavailable.joinToString(", ") { "${it.path}(%04X)".format(it.readStatus) }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (focusedCard.files.any { it.readStatus == 0x6281 }) {
                            Text(
                                stringResource(R.string.home_warning_6281),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (otherCards.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(dockHeight)
                            .zIndex((cards.size + 1).toFloat())
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onExitTapMode
                            )
                    )
                } else {
                    FilledTonalButton(
                        onClick = onExitTapMode,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                            .zIndex((cards.size + 3).toFloat())
                    ) {
                        Text(stringResource(R.string.home_action_back_to_cards))
                    }
                }
            } else if (error != null) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad)
                        .offset(y = selectionTop + peekStep * selectionUnselected.size + cardHeight + 16.dp)
                )
            }
        }
    }
}

@Composable
fun HceCardFace(
    card: HceCard,
    colorIndex: Int = 0,
    hideCardName: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1.586f)
) {
    val bitmap = remember(card.artwork) {
        card.artwork?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val gradient = cardGradients[colorIndex.mod(cardGradients.size)]

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(gradient))
        ) {
            bitmap?.let {
                Image(
                    bitmap = it,
                    contentDescription = stringResource(R.string.card_artwork_content_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (bitmap != null && !hideCardName) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.58f),
                                0.45f to Color.Black.copy(alpha = 0.12f),
                                1f to Color.Transparent
                            )
                        )
                )
            }
            if (!hideCardName) {
                Text(
                    text = card.displayName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                )
            }
        }
    }
}
