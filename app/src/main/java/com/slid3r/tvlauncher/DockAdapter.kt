package com.slid3r.tvlauncher

import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import java.util.Collections

class DockAdapter(
    private val apps: MutableList<AppInfo>,
    private val onFocused: (String) -> Unit,
    private val onClick: (AppInfo) -> Unit,
    private val onOrderChanged: (List<String>) -> Unit
) : RecyclerView.Adapter<DockAdapter.ViewHolder>() {

    private var editingPosition: Int = RecyclerView.NO_POSITION

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.ivAppIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_dock_app, parent, false)
        return ViewHolder(v)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val app = apps[position]
        holder.icon.setImageDrawable(app.icon)

        val isEditing = holder.bindingAdapterPosition == editingPosition
        holder.itemView.alpha = if (isEditing) 0.85f else 1.0f

        holder.itemView.setOnFocusChangeListener { v, hasFocus ->
            v.animate()
                .scaleX(if (hasFocus) 1.15f else 1.0f)
                .scaleY(if (hasFocus) 1.15f else 1.0f)
                .setDuration(130)
                .start()
            if (hasFocus) {
                val pos = holder.bindingAdapterPosition
                if (pos == editingPosition) {
                    onFocused("Переміщення: ◀ / ▶ — позиція, OK — закріпити")
                } else {
                    onFocused(app.label)
                }
            }
        }

        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (editingPosition != RecyclerView.NO_POSITION) {
                editingPosition = RecyclerView.NO_POSITION
                notifyDataSetChanged()
                onOrderChanged(apps.map { it.packageName })
                if (pos != RecyclerView.NO_POSITION) onFocused(apps[pos].label)
            } else {
                onClick(app)
            }
        }

        holder.itemView.setOnLongClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION && apps.size > 1) {
                editingPosition = if (editingPosition == pos) RecyclerView.NO_POSITION else pos
                notifyDataSetChanged()
                if (editingPosition != RecyclerView.NO_POSITION) {
                    onFocused("Переміщення: ◀ / ▶ — позиція, OK — закріпити")
                } else {
                    onFocused(app.label)
                }
            }
            true
        }

        holder.itemView.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && editingPosition != RecyclerView.NO_POSITION) {
                val from = editingPosition
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (from > 0) {
                            Collections.swap(apps, from, from - 1)
                            editingPosition = from - 1
                            notifyItemMoved(from, from - 1)
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (from < apps.size - 1) {
                            Collections.swap(apps, from, from + 1)
                            editingPosition = from + 1
                            notifyItemMoved(from, from + 1)
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_BACK -> {
                        editingPosition = RecyclerView.NO_POSITION
                        notifyDataSetChanged()
                        onOrderChanged(apps.map { it.packageName })
                        onFocused(app.label)
                        return@setOnKeyListener true
                    }
                }
            }
            false
        }
    }

    override fun getItemCount(): Int = apps.size
}
