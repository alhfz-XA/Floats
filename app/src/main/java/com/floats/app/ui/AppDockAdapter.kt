package com.floats.app.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.floats.app.databinding.ItemDockAppBinding
import com.floats.app.model.AppInfo
import com.floats.app.model.OverlayConfig

class AppDockAdapter(
    private var config: OverlayConfig,
    private val onAppClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppDockAdapter.DockViewHolder>() {

    private val items = ArrayList<AppInfo>()

    fun submitList(apps: List<AppInfo>, newConfig: OverlayConfig) {
        config = newConfig.validated()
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
            binding.ivDockIcon.setImageDrawable(app.icon)
            binding.tvDockLabel.text = app.label
            binding.tvDockLabel.visibility = if (config.showAppLabels) View.VISIBLE else View.GONE
            binding.root.setOnClickListener { onAppClick(app) }
        }
    }
}
