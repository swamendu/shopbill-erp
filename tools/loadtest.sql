-- 100,000 invoices spread over the last two years
WITH RECURSIVE c(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM c WHERE i < 100000)
INSERT INTO invoices(number, ts, customerName, customerPhone, paymentMode, subtotal, discount,
                     taxable, cgst, sgst, igst, roundOff, grandTotal, status, createdBy, outletId)
SELECT 'LOAD/' || i,
       (strftime('%s','now') * 1000) - (i * 60000),
       'Load Customer ' || i, '90000' || i, 'Cash',
       118.0, 0, 100.0, 9.0, 9.0, 0, 0, 118.0, 'PAID', 'loadtest', 1
FROM c;
