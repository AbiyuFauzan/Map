package com.example.mapapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RouteAdapter(
    private var routeList: List<RouteOption>,
    private val selectedTransportMode: String,
    private val onRouteSelected: (RouteOption) -> Unit
) : RecyclerView.Adapter<RouteAdapter.RouteViewHolder>() {

    private var selectedIndex = 0

    inner class RouteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvTitle: TextView = itemView.findViewById(R.id.tvRouteTitle)
        val tvVia: TextView = itemView.findViewById(R.id.tvRouteVia)
        val tvDuration: TextView = itemView.findViewById(R.id.tvRouteDuration)
        val tvDistance: TextView = itemView.findViewById(R.id.tvRouteDistance)
        val ivTransportIcon: ImageView = itemView.findViewById(R.id.ivTransportIcon)
        val divider: View = itemView.findViewById(R.id.dividerLine)

        fun bind(route: RouteOption, position: Int) {
            tvTitle.text = "Rute ${position + 1}"
            tvVia.text = "via ${route.summaryVia}"
            tvDuration.text = route.durationText
            tvDistance.text = route.distanceText

            if (selectedTransportMode == "bicycling" || selectedTransportMode == "two-wheeler") {
                ivTransportIcon.setImageResource(android.R.drawable.ic_menu_directions)
            } else {
                ivTransportIcon.setImageResource(android.R.drawable.ic_menu_compass)
            }

            divider.visibility = if (position == routeList.size - 1) View.GONE else View.VISIBLE

            itemView.isSelected = (position == selectedIndex)
            itemView.setOnClickListener {
                val previousIndex = selectedIndex
                selectedIndex = bindingAdapterPosition
                notifyItemChanged(previousIndex)
                notifyItemChanged(selectedIndex)
                onRouteSelected(route)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RouteViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_route_option, parent, false)
        return RouteViewHolder(view)
    }

    override fun onBindViewHolder(holder: RouteViewHolder, position: Int) {
        holder.bind(routeList[position], position)
    }

    override fun getItemCount(): Int = routeList.size

    fun updateRoutes(newRoutes: List<RouteOption>) {
        this.routeList = newRoutes
        this.selectedIndex = 0
        notifyDataSetChanged()
    }
}