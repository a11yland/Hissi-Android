package com.a11yland.hissi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// The bottom sheets' drag handle, which TalkBack and Switch Access offer as
// a button (expand, collapse, dismiss). Material's handle is 32 × 48 dp;
// the box widens the target to 48 dp, past the 44 dp goal
// (ACCESSIBILITY.md), and leaves the drawn bar as it is.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetDragHandle() {
    Box(Modifier.widthIn(min = 48.dp), contentAlignment = Alignment.Center) {
        BottomSheetDefaults.DragHandle()
    }
}
