package com.cardash.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardash.Actions
import com.cardash.Fav
import com.cardash.Perms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Big buttons for your starred contacts. */
@Composable
fun CallSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val favs by produceState<List<Fav>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { Perms.favourites(ctx) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(C.Card)
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Call", 24.sp, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(C.Card2).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, "Close", tint = C.White) }
            }
            val list = favs
            when {
                list == null -> T("Loading…", 15.sp, color = C.Muted)
                list.isEmpty() -> T(
                    if (Perms.contacts(ctx)) "Star contacts in your Contacts app and they show up here."
                    else "Allow Contacts and calls in CarDash settings to see your favourites here.",
                    15.sp, color = C.Muted, maxLines = 3,
                )
                else -> LazyColumn(
                    Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list) { f ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(C.Card2)
                                .clickable {
                                    onClose()
                                    Actions.call(ctx, f.number)
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(C.Accent),
                                contentAlignment = Alignment.Center,
                            ) { T(f.name.take(1).uppercase(), 20.sp, weight = FontWeight.Medium) }
                            Spacer(Modifier.width(14.dp))
                            T(f.name, 19.sp, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.Phone, "Call", tint = C.Mint, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(C.Card2)
                    .clickable {
                        onClose()
                        Actions.openDialer(ctx)
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Dialpad, null, tint = C.AccentIcon)
                Spacer(Modifier.width(10.dp))
                T("Open dialer", 17.sp, weight = FontWeight.Medium)
            }
        }
    }
}
