package com.macjim.saleskiosk.pdf;

/** Header text plus the mapped tables for one business date. */
public final class ReportDocument {

    public String businessDate = "";
    public String storeName = "";
    public String storeLocation = "";
    public String storeCode = "";
    public String cashierName = "";
    public String transactionDate = "";
    public String generated = "";
    public String status = "Not yet sent";
    public String appVersion = "";
    public PdfRowMapper.Report body;
}
