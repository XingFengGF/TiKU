package com.example.gaokaoaiplanner.ui.plan

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.R

class SwipeToSkipCallback(
    private val context: Context,
    private val adapter: TaskAdapter
) : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {

    private val skipIcon: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_skip)
    private val completeIcon: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_check)
    private val skipBackgroundPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.red_500)
    }
    private val completeBackgroundPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.green_500)
    }

    override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float {
        return 0.4f // 滑动触发阈值为卡片宽度的40%
    }

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean = false

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
        val position = viewHolder.adapterPosition
        val task = adapter.getTaskAt(position)
        if (direction == ItemTouchHelper.LEFT) {
            // 左滑：跳过任务
            adapter.removeItem(position)
        } else if (direction == ItemTouchHelper.RIGHT) {
            // 右滑：完成任务
            adapter.completeTask(task.id)
        }
    }

    override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        val itemView = viewHolder.itemView
        
        // 左滑：显示红色跳过按钮
        if (dX < 0) {
            val iconMargin = (itemView.height - (skipIcon?.intrinsicHeight ?: 0)) / 2
            val iconTop = itemView.top + iconMargin
            val iconBottom = iconTop + (skipIcon?.intrinsicHeight ?: 0)
            val iconLeft = itemView.right - iconMargin - (skipIcon?.intrinsicWidth ?: 0)
            val iconRight = itemView.right - iconMargin
            skipIcon?.setBounds(iconLeft, iconTop, iconRight, iconBottom)

            val backgroundRect = RectF(
                itemView.right + dX,
                itemView.top.toFloat(),
                itemView.right.toFloat(),
                itemView.bottom.toFloat()
            )
            c.drawRect(backgroundRect, skipBackgroundPaint)
            skipIcon?.draw(c)
        }
        // 右滑：显示绿色完成按钮
        else if (dX > 0) {
            val iconMargin = (itemView.height - (completeIcon?.intrinsicHeight ?: 0)) / 2
            val iconTop = itemView.top + iconMargin
            val iconBottom = iconTop + (completeIcon?.intrinsicHeight ?: 0)
            val iconLeft = itemView.left + iconMargin
            val iconRight = itemView.left + iconMargin + (completeIcon?.intrinsicWidth ?: 0)
            completeIcon?.setBounds(iconLeft, iconTop, iconRight, iconBottom)

            val backgroundRect = RectF(
                itemView.left.toFloat(),
                itemView.top.toFloat(),
                itemView.left + dX,
                itemView.bottom.toFloat()
            )
            c.drawRect(backgroundRect, completeBackgroundPaint)
            completeIcon?.draw(c)
        }

        super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
    }
}
