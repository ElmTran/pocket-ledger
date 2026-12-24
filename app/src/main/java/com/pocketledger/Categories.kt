package com.pocketledger

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private data class Badge(@param:StringRes val label: Int, val icon: ImageVector, val color: Int)

// Keys are the original MyMoney values. Translations never become database keys.
private val expenses = with(Icons.Rounded) {
    mapOf(
        "Food" to Badge(R.string.cat_food, Restaurant, 0),
        "Transportation" to Badge(R.string.cat_transport, DirectionsBus, 1),
        "Bills" to Badge(R.string.cat_bills, Icons.AutoMirrored.Rounded.ReceiptLong, 3),
        "Health" to Badge(R.string.cat_health, MedicalServices, 4),
        "Home" to Badge(R.string.cat_home, House, 2),
        "Beauty" to Badge(R.string.cat_beauty, Spa, 3),
        "Clothing" to Badge(R.string.cat_clothing, Checkroom, 2),
        "Entertainment" to Badge(R.string.cat_fun, Movie, 0),
        "Travel" to Badge(R.string.cat_travel, FlightTakeoff, 1),
        "Social" to Badge(R.string.cat_social, Groups, 4),
        "Education" to Badge(R.string.cat_education, School, 2),
        "Electronics" to Badge(R.string.cat_electronics, Devices, 3),
        "Shopping" to Badge(R.string.cat_shopping, ShoppingBag, 0),
        "Car" to Badge(R.string.cat_car, DirectionsCar, 1),
        "Baby" to Badge(R.string.cat_baby, ChildFriendly, 3),
        "Gifts" to Badge(R.string.cat_gift, Redeem, 0),
        "Sports" to Badge(R.string.cat_sport, FitnessCenter, 4),
    )
}
private val incomes = with(Icons.Rounded) {
    mapOf(
        "Salary" to Badge(R.string.cat_salary, AccountBalanceWallet, 4),
        "Awards" to Badge(R.string.cat_awards, CardGiftcard, 2),
        "Lottery" to Badge(R.string.cat_lottery, ConfirmationNumber, 0),
        "Refunds" to Badge(R.string.cat_refunds, CurrencyExchange, 4),
        "Rental" to Badge(R.string.cat_rental, House, 3),
        "Reversal" to Badge(R.string.cat_reversal, Payments, 1),
        "Sale" to Badge(R.string.cat_sale, Sell, 2),
        "Coupons" to Badge(R.string.cat_coupons, LocalActivity, 1),
        "Grants" to Badge(R.string.cat_grants, LocalAtm, 4),
    )
}
val expenseCategoryKeys = expenses.keys.toList()
val incomeCategoryKeys = incomes.keys.toList()
private val categories = expenses + incomes + mapOf(
    "Other" to Badge(R.string.cat_other, Icons.Rounded.MoreHoriz, 1),
    "未分类" to Badge(R.string.uncategorized, Icons.Rounded.Category, 1),
)
private val funds = with(Icons.Rounded) {
    mapOf(
        "旅行基金" to Badge(R.string.fund_travel, FlightTakeoff, 1),
        "医疗健康" to Badge(R.string.fund_health, MedicalServices, 4),
    )
}

fun Resources.categoryName(raw: String): String =
    categories[raw.ifBlank { "未分类" }]?.let { getString(it.label) } ?: raw

@Composable
fun categoryLabel(raw: String): String = LocalResources.current.categoryName(raw)

@Composable
fun specialLabel(raw: String): String = funds[raw]?.let { LocalResources.current.getString(it.label) } ?: raw

@Composable
fun CategoryIcon(raw: String, size: Dp = 40.dp) = RoundIcon(categories[raw], size, Icons.Rounded.Category)

@Composable
fun SpecialIcon(raw: String, size: Dp = 40.dp) = RoundIcon(funds[raw], size, Icons.Rounded.Savings)

@Composable
private fun RoundIcon(badge: Badge?, size: Dp, fallback: ImageVector) {
    val color = badge?.let { ledgerAppColors().categoryPalette[it.color] } ?: MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.size(size).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Icon(badge?.icon ?: fallback, null, Modifier.size(size * 0.56f), tint = MaterialTheme.colorScheme.surface)
    }
}
