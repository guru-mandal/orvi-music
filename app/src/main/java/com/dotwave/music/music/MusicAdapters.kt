package com.dotwave.music.music

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.dotwave.music.R
import com.dotwave.music.databinding.ItemMusicArtistBinding
import com.dotwave.music.databinding.ItemMusicCollectionBinding
import com.dotwave.music.databinding.ItemMusicHeroBinding
import com.dotwave.music.databinding.ItemMusicTrackBinding
import com.dotwave.music.databinding.ItemMusicVideoBinding

private fun animateMusicItemEntrance(view: View, position: Int, lastAnimatedPos: Int): Int {
    if (position <= lastAnimatedPos) {
        view.animate().cancel()
        view.alpha = 1f
        view.translationY = 0f
        view.scaleX = 1f
        view.scaleY = 1f
        return lastAnimatedPos
    }
    val ctx = view.context
    if (MusicThemeManager.isReducedMotion(ctx)) {
        view.alpha = 1f
        view.translationY = 0f
        view.scaleX = 1f
        view.scaleY = 1f
        return position
    }
    val dp = ctx.resources.displayMetrics.density
    view.animate().cancel()
    view.alpha = 0f
    view.translationY = 14f * dp
    view.scaleX = 0.96f
    view.scaleY = 0.96f
    view.animate()
        .alpha(1f)
        .translationY(0f)
        .scaleX(1f)
        .scaleY(1f)
        .setStartDelay((position.coerceAtMost(5) * 26L))
        .setDuration(240L)
        .start()
    return position
}

class MusicArtistAdapter(
    private var items: List<MusicArtist>,
    private val onClick: (MusicArtist) -> Unit
) : RecyclerView.Adapter<MusicArtistAdapter.VH>() {

    private var lastAnimatedPos = -1
    inner class VH(val b: ItemMusicArtistBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemMusicArtistBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val artist = items[position]
        val ctx = holder.itemView.context
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        holder.b.artistArtCard.radius = when (theme.uiArchitecture) {
            "nothing_dots" -> 12f * dp
            "lime_volt" -> 18f * dp
            else -> 42f * dp
        }
        holder.b.artistArtCard.strokeColor = if (theme.uiArchitecture == "violet_halo" || theme.uiArchitecture == "lime_volt" || theme.isNothingMono) {
            if (theme.isNothingMono) Color.parseColor("#D71921") else theme.accentColor
        } else {
            theme.strokeColor
        }
        holder.b.artistName.text = artist.name
        holder.b.artistName.setTextColor(theme.primaryTextColor)
        if (artist.imageUrl.isNotBlank()) {
            holder.b.artistArt.imageTintList = null
            holder.b.artistArt.load(artist.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_nexplay_music)
                error(R.drawable.ic_nexplay_music)
            }
        } else {
            holder.b.artistArt.setImageResource(R.drawable.ic_nexplay_music)
            holder.b.artistArt.imageTintList = ColorStateList.valueOf(theme.accentColor)
        }
        holder.b.root.setOnClickListener {
            MusicHaptics.tick(it)
            onClick(artist)
        }
        lastAnimatedPos = animateMusicItemEntrance(holder.itemView, position, lastAnimatedPos)
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<MusicArtist>) {
        lastAnimatedPos = -1
        items = newItems
        notifyDataSetChanged()
    }
}

class MusicHeroAdapter(
    private var items: List<MusicTrack>,
    private val onClick: (MusicTrack, Int) -> Unit
) : RecyclerView.Adapter<MusicHeroAdapter.VH>() {

    private var lastAnimatedPos = -1
    inner class VH(val b: ItemMusicHeroBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemMusicHeroBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density

        holder.b.heroCard.radius = when (theme.uiArchitecture) {
            "nothing_dots" -> 12f * dp
            "lime_volt" -> 20f * dp
            else -> 26f * dp
        }
        holder.b.heroCard.strokeColor = if (theme.isNothingMono) theme.strokeColor else ColorUtils.setAlphaComponent(theme.strokeColor, 175)
        holder.b.heroScrim.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.TRANSPARENT, Color.parseColor("#9A07090F"), Color.parseColor("#EC07090F"))
        )
        holder.b.heroBadge.background = GradientDrawable().apply {
            cornerRadius = 14f * dp
            setColor(Color.parseColor("#7A060912"))
            setStroke((1f * dp).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(theme.accentColor, 140))
        }
        holder.b.heroBadge.text = "FEATURED • ${item.displayQualityBadge()}"
        holder.b.heroDurationBadge.background = GradientDrawable().apply {
            cornerRadius = 14f * dp
            setColor(Color.parseColor("#66060912"))
            setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor("#3DFFFFFF"))
        }
        holder.b.heroDurationBadge.text = if (item.durationSec > 0) item.formattedDuration() else "HD MIX"
        holder.b.heroTitle.text = item.title
        holder.b.heroArtist.text = item.artist
        holder.b.heroPlayWrap.background = if (theme.isNothingMono) {
            DotBorderDrawable(
                fillColor = if (theme.isLight) Color.parseColor("#0A0A0C") else Color.WHITE,
                dotStrokeColor = Color.parseColor("#D71921"),
                radiusDp = 23f,
                density = dp,
                dotSizeDp = 1.6f,
                dotGapDp = 3.2f
            )
        } else {
            PolygonCookieDrawable(theme.accentColor, sides = 10, indent = 0.08f)
        }
        holder.b.heroPlayIcon.imageTintList = ColorStateList.valueOf(
            if (theme.isNothingMono) (if (theme.isLight) Color.WHITE else Color.BLACK)
            else MusicThemeManager.ctaTextColor(theme)
        )

        if (item.imageUrl.isNotBlank()) {
            holder.b.heroArt.imageTintList = null
            holder.b.heroArt.load(item.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music)
                error(R.drawable.ic_music)
            }
        } else {
            holder.b.heroArt.setImageResource(R.drawable.ic_music)
            holder.b.heroArt.imageTintList = ColorStateList.valueOf(theme.accentColor)
        }
        holder.b.root.setOnClickListener {
            MusicHaptics.tick(it)
            onClick(item, position)
        }
        lastAnimatedPos = animateMusicItemEntrance(holder.itemView, position, lastAnimatedPos)
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<MusicTrack>) {
        lastAnimatedPos = -1
        items = newItems
        notifyDataSetChanged()
    }
}

class MusicCollectionAdapter(
    private var items: List<MusicCollection>,
    private val onClick: (MusicCollection) -> Unit
) : RecyclerView.Adapter<MusicCollectionAdapter.VH>() {

    private var lastAnimatedPos = -1
    inner class VH(val b: ItemMusicCollectionBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemMusicCollectionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density

        holder.b.collectionArtCard.radius = when (theme.uiArchitecture) {
            "nothing_dots" -> 10f * dp
            "vinyl_studio" -> 16f * dp
            else -> 18f * dp
        }
        holder.b.collectionArtCard.strokeColor = theme.strokeColor
        holder.b.collectionPlayBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                when (theme.uiArchitecture) {
                    "lime_volt" -> theme.accentColor
                    "ember_glass" -> ColorUtils.setAlphaComponent(theme.accentColor, 224)
                    else -> Color.parseColor("#88090D16")
                }
            )
        }
        holder.b.collectionTitle.text = item.title
        holder.b.collectionTitle.setTextColor(theme.primaryTextColor)
        holder.b.collectionSub.text = item.subtitle.ifBlank { item.type.uppercase() }
        holder.b.collectionSub.setTextColor(theme.mutedTextColor)

        holder.b.collectionArt.load(item.imageUrl) {
            crossfade(true)
            placeholder(R.drawable.ic_music)
            error(R.drawable.ic_music)
        }
        holder.b.root.setOnClickListener {
            MusicHaptics.tick(it)
            onClick(item)
        }
        lastAnimatedPos = animateMusicItemEntrance(holder.itemView, position, lastAnimatedPos)
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<MusicCollection>) {
        lastAnimatedPos = -1
        items = newItems
        notifyDataSetChanged()
    }
}

class MusicVideoAdapter(
    private var items: List<MusicTrack>,
    private val onClick: (MusicTrack, Int) -> Unit
) : RecyclerView.Adapter<MusicVideoAdapter.VH>() {

    private var lastAnimatedPos = -1
    inner class VH(val b: ItemMusicVideoBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemMusicVideoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density

        holder.b.videoCard.setCardBackgroundColor(theme.surfaceColor)
        holder.b.videoCard.strokeColor = theme.strokeColor
        holder.b.videoTitle.text = item.title
        holder.b.videoTitle.setTextColor(theme.primaryTextColor)
        holder.b.videoArtist.text = item.artist
        holder.b.videoArtist.setTextColor(theme.mutedTextColor)
        holder.b.videoPlayBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(theme.accentColor, 224))
        }
        holder.b.videoDurBadge.text = if (item.durationSec > 0) item.formattedDuration() else "VIDEO"
        holder.b.videoDurBadge.background = GradientDrawable().apply {
            cornerRadius = 6f * dp
            setColor(Color.parseColor("#B3000000"))
        }
        holder.b.videoThumb.load(item.imageUrl) {
            crossfade(true)
            placeholder(R.drawable.ic_music)
            error(R.drawable.ic_music)
        }
        holder.b.root.setOnClickListener { onClick(item, position) }
        lastAnimatedPos = animateMusicItemEntrance(holder.itemView, position, lastAnimatedPos)
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<MusicTrack>) {
        lastAnimatedPos = -1
        items = newItems
        notifyDataSetChanged()
    }
}

class MusicTrackAdapter(
    private var items: List<MusicTrack>,
    private val onPlayClick: (MusicTrack, Int) -> Unit,
    private val onLikeClick: (MusicTrack) -> Unit,
    private val onDownloadClick: (MusicTrack) -> Unit,
    private val onDeleteClick: ((MusicTrack) -> Unit)? = null,
    private val onMoreClick: ((MusicTrack) -> Unit)? = null,
    private val isQueueMode: Boolean = false,
    private val onRemoveAt: ((Int) -> Unit)? = null
) : RecyclerView.Adapter<MusicTrackAdapter.VH>() {

    private var activeTrackId: String = ""
    private var isPlayingNow: Boolean = false
    private var likedIds: Set<String> = emptySet()
    private var lastAnimatedPos = -1

    inner class VH(val b: ItemMusicTrackBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemMusicTrackBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val track = items[position]
        val ctx = holder.itemView.context
        val theme = MusicThemeManager.current(ctx)
        val dp = ctx.resources.displayMetrics.density
        val isActive = track.id == activeTrackId
        val isLiked = likedIds.contains(track.id)

        holder.b.trackCard.radius = when (theme.uiArchitecture) {
            "nothing_dots" -> 12f * dp
            "lime_volt" -> 18f * dp
            else -> 16f * dp
        }
        holder.b.trackCard.setCardBackgroundColor(
            if (isActive) ColorUtils.blendARGB(theme.surfaceColor, theme.accentColor, if (theme.isLight) 0.14f else 0.22f)
            else ColorUtils.setAlphaComponent(theme.surfaceColor, if (theme.isLight) 248 else 224)
        )
        holder.b.trackCard.strokeColor = if (isActive) theme.accentColor else theme.strokeColor
        holder.b.trackCard.strokeWidth = ((if (isActive) 1.5f else 1f) * dp).toInt().coerceAtLeast(1)
        holder.b.trackTitle.typeface = if (theme.isNothingMono) android.graphics.Typeface.MONOSPACE else android.graphics.Typeface.DEFAULT_BOLD

        holder.b.trackTitle.text = track.title
        holder.b.trackTitle.setTextColor(if (isActive) theme.accentColor else theme.primaryTextColor)
        holder.b.trackArtist.text = if (track.album.isNotBlank() && !track.album.equals(track.title, true)) {
            "${track.artist}  •  ${track.album}"
        } else {
            track.artist
        }
        holder.b.trackArtist.setTextColor(theme.mutedTextColor)

        val badgeText = track.displayQualityBadge()
        holder.b.trackBadge.text = badgeText
        holder.b.trackBadge.setTextColor(if (isActive) theme.accentColor else theme.mutedTextColor)
        holder.b.trackBadge.background = MusicThemeManager.pillDrawable(
            ColorUtils.setAlphaComponent(theme.accentColor, if (isActive) 45 else 24),
            ColorUtils.setAlphaComponent(theme.strokeColor, 140),
            8f,
            dp
        )

        holder.b.trackDuration.text = if (track.durationSec > 0) track.formattedDuration() else ""
        holder.b.trackDuration.setTextColor(theme.mutedTextColor)

        holder.b.trackPlayingIcon.visibility = if (isActive) View.VISIBLE else View.GONE
        holder.b.trackPlayingIcon.setImageResource(
            if (isActive && isPlayingNow) R.drawable.ic_pause else R.drawable.ic_play_arrow_solid
        )
        holder.b.trackPlayingIcon.imageTintList = ColorStateList.valueOf(Color.WHITE)
        holder.b.trackPlayingIcon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(theme.accentColor, 220))
        }
        holder.b.trackPlayingIcon.clearAnimation()
        if (isActive && isPlayingNow) {
            holder.b.trackPlayingIcon.animate()
                .scaleX(1.1f).scaleY(1.1f)
                .setDuration(550L)
                .withEndAction {
                    holder.b.trackPlayingIcon.animate().scaleX(1f).scaleY(1f).setDuration(550L).start()
                }.start()
        } else {
            holder.b.trackPlayingIcon.scaleX = 1f
            holder.b.trackPlayingIcon.scaleY = 1f
        }

        if (track.imageUrl.isNotBlank()) {
            holder.b.trackArt.load(track.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music)
                error(R.drawable.ic_music)
            }
        } else {
            holder.b.trackArt.setImageResource(R.drawable.ic_music)
            holder.b.trackArt.imageTintList = ColorStateList.valueOf(theme.accentColor)
        }
        if (track.imageUrl.isNotBlank()) {
            holder.b.trackArt.imageTintList = null
        }

        holder.b.trackLikeBtn.visibility = if (isQueueMode) View.GONE else View.VISIBLE
        holder.b.trackLikeBtn.setImageResource(if (isLiked) R.drawable.ic_heart else R.drawable.ic_heart_outline)
        holder.b.trackLikeBtn.imageTintList = ColorStateList.valueOf(
            if (isLiked) (if (theme.isNothingMono) Color.parseColor("#D71921") else Color.parseColor("#EC4899"))
            else theme.mutedTextColor
        )

        holder.b.trackDownloadBtn.visibility = if (isQueueMode || track.localUri.isNotBlank()) View.GONE else View.VISIBLE
        holder.b.trackDownloadBtn.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)

        val canDelete = if (isQueueMode) (!isActive && onRemoveAt != null) else (track.id.startsWith("offline_") && onDeleteClick != null)
        holder.b.trackDeleteBtn.visibility = if (canDelete) View.VISIBLE else View.GONE
        holder.b.trackDeleteBtn.setImageResource(if (isQueueMode) R.drawable.ic_close else R.drawable.ic_delete_bin)
        holder.b.trackDeleteBtn.imageTintList = ColorStateList.valueOf(
            if (isQueueMode) theme.mutedTextColor else Color.parseColor("#EF4444")
        )

        holder.b.trackMoreBtn.visibility = if (onMoreClick != null) View.VISIBLE else View.GONE
        holder.b.trackMoreBtn.imageTintList = ColorStateList.valueOf(theme.mutedTextColor)

        holder.b.root.setOnClickListener {
            MusicHaptics.tick(it)
            val pos = holder.bindingAdapterPosition
            if (pos >= 0) onPlayClick(items.getOrNull(pos) ?: track, pos)
        }
        holder.b.root.setOnLongClickListener {
            MusicHaptics.confirm(it)
            onMoreClick?.invoke(track)
            onMoreClick != null
        }
        holder.b.trackLikeBtn.setOnClickListener {
            MusicHaptics.click(it)
            onLikeClick(track)
        }
        holder.b.trackDownloadBtn.setOnClickListener {
            MusicHaptics.click(it)
            onDownloadClick(track)
        }
        holder.b.trackDeleteBtn.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (isQueueMode && pos >= 0) {
                onRemoveAt?.invoke(pos)
            } else {
                onDeleteClick?.invoke(track)
            }
        }
        holder.b.trackMoreBtn.setOnClickListener { onMoreClick?.invoke(track) }
        if (!isQueueMode) {
            lastAnimatedPos = animateMusicItemEntrance(holder.itemView, position, lastAnimatedPos)
        }
    }

    override fun getItemCount(): Int = items.size

    fun update(newItems: List<MusicTrack>) {
        if (items.size == newItems.size && items.indices.all { items[it].id == newItems[it].id }) {
            items = newItems
            return
        }
        lastAnimatedPos = -1
        items = newItems
        notifyDataSetChanged()
    }

    fun moveLocal(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices || from == to) return
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        items = mutable
        notifyItemMoved(from, to)
    }

    fun updatePlaybackMeta(trackId: String, playing: Boolean, liked: Set<String>) {
        val changed = trackId != activeTrackId || playing != isPlayingNow || liked != likedIds
        activeTrackId = trackId
        isPlayingNow = playing
        likedIds = liked
        if (changed) notifyDataSetChanged()
    }
}
