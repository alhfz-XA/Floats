package com.floats.app.ui

import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.floats.app.databinding.ItemDockAppBinding
import com.floats.app.model.AppInfo
import com.floats.app.model.OverlayConfig

class AppDockAdapter(
    private var config: OverlayConfig,
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: ((AppInfo) -> Unit)? = null
) : RecyclerView.Adapter<AppDockAdapter.DockViewHolder>() {

    private val items = mutableListOf<AppInfo>()

    fun submitList(apps: List<AppInfo>, updatedConfig: OverlayConfig = config) {
        config = updatedConfig
        items.clear()
        items.addAll(apps)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DockViewHolder {
        val binding = ItemDockAppBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return DockViewHolder(binding)
    }

    override fun onBindViewHolder(holder: DockViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class DockViewHolder(
        private val binding: ItemDockAppBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(app: AppInfo) {
            val context = binding.root.context
            val iconDp = 36 + (config.iconSizeLevel * 6)
            val iconPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                iconDp.toFloat(),
                context.resources.displayMetrics
            ).toInt()

            val params = binding.ivAppIcon.layoutParams
            if (params.width != iconPx || params.height != iconPx) {
                params.width = iconPx
                params.height = iconPx
                binding.ivAppIcon.layoutParams = params
            }

            binding.ivAppIcon.setImageDrawable(app.icon)
            binding.tvAppLabel.text = app.label
            binding.tvAppLabel.visibility = if (config.showAppLabels) View.VISIBLE else View.GONE

            binding.root.setOnClickListener { onAppClick(app) }
            binding.root.setOnLongClickListener {
                onAppLongClick?.invoke(app)
                onAppLongClick != null
            }
        }
    }
}
