package io.github.hjwon06.stockchart

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

class StockAdapter(
    private val onClick: (StockSummary) -> Unit,
) : RecyclerView.Adapter<StockAdapter.Holder>() {

    private var items: List<StockSummary> = emptyList()

    /**
     * 첫 목록은 통째로, 그 뒤는 DiffUtil 로 바뀐 행만 다시 그린다.
     * 값이 바뀐 행에는 payload(오름 +1 · 내림 -1 · 그대로 0)를 실어, 행을 새로 만들지 않고 글자만 갈고 배경을 깜빡인다.
     */
    fun submit(list: List<StockSummary>) {
        val old = items
        items = list
        if (old.isEmpty()) {
            notifyDataSetChanged()
            return
        }
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = list.size
            override fun areItemsTheSame(o: Int, n: Int) = old[o].series.code == list[n].series.code
            override fun areContentsTheSame(o: Int, n: Int) =
                old[o].hasData == list[n].hasData &&
                    old[o].lastClose == list[n].lastClose && old[o].prevClose == list[n].prevClose

            override fun getChangePayload(o: Int, n: Int): Any = list[n].lastClose.compareTo(old[o].lastClose)
        }).dispatchUpdatesTo(this)
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_stock, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.name.text = item.series.name
        holder.code.text = item.series.code
        holder.clearFlash()
        bindValues(holder, item)
    }

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }
        bindValues(holder, items[position])
        val direction = payloads[payloads.size - 1] as? Int ?: 0
        if (direction != 0) holder.flash(if (direction > 0) R.color.replay_up else R.color.replay_down)
    }

    private fun bindValues(holder: Holder, item: StockSummary) {
        val context = holder.itemView.context
        if (item.hasData) {
            holder.close.text = item.closeText
            holder.change.text = context.getString(R.string.change_format, item.changeText, item.pctText)
        } else {
            holder.close.setText(R.string.no_data)
            holder.change.text = ""
        }
        val color = when {
            item.change > 0 -> R.color.price_up
            item.change < 0 -> R.color.price_down
            else -> R.color.text_secondary
        }
        holder.change.setTextColor(ContextCompat.getColor(context, color))
        holder.itemView.setOnClickListener { onClick(item) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.name)
        val code: TextView = view.findViewById(R.id.code)
        val close: TextView = view.findViewById(R.id.close)
        val change: TextView = view.findViewById(R.id.change)

        private val clear = Runnable { clearFlash() }

        /** 행 배경을 [FLASH_MS] 동안 [colorRes] 로 칠했다가 원래 흰 바탕으로 되돌린다. */
        fun flash(colorRes: Int) {
            itemView.removeCallbacks(clear)
            itemView.setBackgroundColor(ContextCompat.getColor(itemView.context, colorRes))
            itemView.postDelayed(clear, FLASH_MS)
        }

        fun clearFlash() {
            itemView.removeCallbacks(clear)
            itemView.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.surface))
        }
    }

    private companion object {
        const val FLASH_MS = 400L
    }
}
