package io.github.hjwon06.stockchart

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.hjwon06.stockchart.chart.ChartActivity
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val adapter = StockAdapter { item ->
        startActivity(
            Intent(this, ChartActivity::class.java)
                .putExtra(ChartActivity.EXTRA_CODE, item.series.code),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<RecyclerView>(R.id.stock_list).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }

        val status = findViewById<View>(R.id.status)
        lifecycleScope.launch {
            try {
                adapter.submit(StockRepository(this@MainActivity).loadAll().map(::StockSummary))
            } catch (e: Exception) {
                status.visibility = View.VISIBLE
            }
        }
    }
}
