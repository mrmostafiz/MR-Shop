/**
 * MR Shop - Google Sheets Summary Reports Helper
 */
function buildSpreadsheetSummary(ss) {
  var salesSheet = ss.getSheetByName("Sales");
  var expensesSheet = ss.getSheetByName("Expenses");
  var productsSheet = ss.getSheetByName("Products");

  var totalSales = 0;
  var totalGrossProfit = 0;
  if (salesSheet && salesSheet.getLastRow() >= 2) {
    var sRows = salesSheet.getRange(2, 1, salesSheet.getLastRow() - 1, 12).getValues();
    for (var i = 0; i < sRows.length; i++) {
      totalSales += Number(sRows[i][7] || 0);
      totalGrossProfit += Number(sRows[i][11] || 0);
    }
  }

  var totalExpenses = 0;
  if (expensesSheet && expensesSheet.getLastRow() >= 2) {
    var eRows = expensesSheet.getRange(2, 1, expensesSheet.getLastRow() - 1, 4).getValues();
    for (var j = 0; j < eRows.length; j++) {
      totalExpenses += Number(eRows[j][3] || 0);
    }
  }

  return {
    totalSales: totalSales,
    totalExpenses: totalExpenses,
    grossProfit: totalGrossProfit,
    netProfit: totalGrossProfit - totalExpenses,
    totalProducts: productsSheet ? Math.max(0, productsSheet.getLastRow() - 1) : 0
  };
}
