package com.floats.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.floats.app.databinding.ItemSelectorAppBinding
import com.floats.app.model.AppInfo

class AppSelectorAdapter(
    private val onToggleApp: (AppInfo, Boolean) -> Unit,
    private val onPickCustomIcon: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppSelectorAdapter.SelectorViewHolder>() {

    private val allItems = mutableListOf<AppInfo>()
    private val filteredItems = mutableListOf<AppInfo>()
    private var currentQuery: String = ""

    fun submitList(apps: List<AppInfo>) {
        allItems.clear()
        allItems.addAll(apps)
        applyFilter(currentQuery)
    }

    fun filter(query: String) {
        currentQuery = query.trim()
        applyFilter(currentQuery)
    }

    private fun updateSelectionInMemory(packageName: String, isSelected: Boolean) {
        val allIndex = allItems.indexOfFirst { it.packageName == packageName }
        if (allIndex >= 0) {
            allItems[allIndex] = allItems[allIndex].copy(isSelected = isSelected)
        }
        val filteredIndex = filteredItems.indexOfFirst { it.packageName == packageName }
        if (filteredIndex >= 0) {
            filteredItems[filteredIndex] = filteredItems[filteredIndex].copy(isSelected = isSelected)
        }
    }

    private fun applyFilter(query: String) {
        filteredItems.clear()
        if (query.isEmpty()) {
            filteredItems.addAll(allItems)
        } else {
            val lower = query.lowercase()
            filteredItems.addAll(
                allItems.filter {
                    it.label.lowercase().contains(lower) ||
                        it.packageName.lowercase().contains(lower)
                }
            )
        }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SelectorViewHolder {
        val binding = ItemSelectorAppBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SelectorViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SelectorViewHolder, position: Int) {
        holder.bind(filteredItems[position])
    }

    override fun getItemCount(): Int = filteredItems.size

    inner class SelectorViewHolder(
        private val binding: ItemSelectorAppBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(app: AppInfo) {
            binding.ivSelectorIcon.setImageDrawable(app.icon)
            binding.tvSelectorLabel.text = app.label
            binding.tvSelectorPackage.text = app.packageName

            binding.cbSelectApp.setOnCheckedChangeListener(null)
            binding.cbSelectApp.isChecked = app.isSelected
            binding.cbSelectApp.setOnCheckedChangeListener { _, isChecked ->
                updateSelectionInMemory(app.packageName, isChecked)
                onToggleApp(app.copy(isSelected = isChecked), isChecked)
            }

            binding.root.setOnClickListener {
                val nextState = !binding.cbSelectApp.isChecked
                binding.cbSelectApp.isChecked = nextState
            }

            binding.btnPickIcon.setOnClickListener {
                onPickCustomIcon(app)
            }
        }
    }
}
