package com.focuslock.app

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.focuslock.app.databinding.ItemAppBinding

data class AppEntry(
    val name: String,
    val packageName: String,
    val icon: Drawable
)

class AppAdapter(
    private val maxSelection: Int = Int.MAX_VALUE,
    private val onSelectionChanged: (Set<String>) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    private var allApps: List<AppEntry> = emptyList()
    private var filteredApps: List<AppEntry> = emptyList()
    private val selectedPackages = linkedSetOf<String>()

    fun submitList(apps: List<AppEntry>, preselected: Collection<String> = emptyList()) {
        allApps = apps
        filteredApps = apps
        selectedPackages.clear()
        for (pkg in preselected) {
            if (apps.any { it.packageName == pkg } && selectedPackages.size < maxSelection) {
                selectedPackages.add(pkg)
            }
        }
        notifyDataSetChanged()
        onSelectionChanged(selectedPackages.toSet())
    }

    fun filter(query: String) {
        val q = query.trim().lowercase()
        filteredApps = if (q.isEmpty()) {
            allApps
        } else {
            allApps.filter {
                it.name.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        notifyDataSetChanged()
    }

    fun getSelectedPackages(): Set<String> = selectedPackages.toSet()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    override fun getItemCount(): Int = filteredApps.size

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(filteredApps[position])
    }

    inner class AppViewHolder(private val binding: ItemAppBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: AppEntry) {
            val context = binding.root.context
            binding.ivAppIcon.setImageDrawable(entry.icon)
            binding.tvAppName.text = entry.name
            binding.tvPackageName.text = entry.packageName

            val isSelected = selectedPackages.contains(entry.packageName)
            binding.cbSelected.isChecked = isSelected
            binding.cardApp.setCardBackgroundColor(
                ContextCompat.getColor(
                    context,
                    if (isSelected) R.color.selected_tint else R.color.card_bg
                )
            )

            binding.root.setOnClickListener {
                if (selectedPackages.contains(entry.packageName)) {
                    selectedPackages.remove(entry.packageName)
                } else if (selectedPackages.size < maxSelection) {
                    selectedPackages.add(entry.packageName)
                }
                notifyItemChanged(adapterPosition)
                onSelectionChanged(selectedPackages.toSet())
            }
        }
    }
}
