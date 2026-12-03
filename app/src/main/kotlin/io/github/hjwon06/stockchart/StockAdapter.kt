package io.github.hjwon06.stockchart

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class StockAdapter(
    private val onClick: (StockSummary) -> Unit,
) : RecyclerView.Adapter<StockAdapter.Holder>() {

    private var items: List<StockSummary> = emptyList()

    fun submit(list: List<StockSummary>) {
        items = list
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_stock, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.name.text = item.series.name
        holder.code.text = item.series.code
        holder.close.text = item.closeText
        holder.change.text = holder.itemView.context.getString(
            R.string.change_format, item.changeText, item.pctText,
        )
        val color = when {
            item.change > 0 -> R.color.price_up
            item.change < 0 -> R.color.price_down
            else -> R.color.text_secondary
        }
        holder.change.setTextColor(ContextCompat.getColor(holder.itemView.context, color))
        holder.itemView.setOnClickListener { onClick(item) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.name)
        val code: TextView = view.findViewById(R.id.code)
        val close: TextView = view.findViewById(R.id.close)
        val change: TextView = view.findViewById(R.id.change)
    }
}
