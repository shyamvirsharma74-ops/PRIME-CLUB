import React, { useEffect, useState } from "react";
import QRCode from "qrcode";
import { formatInr } from "../types";

export function UpiQrCard({
  upiUri,
  orderRef,
  amountInr,
  merchantUpiId,
}: {
  upiUri: string;
  orderRef: string;
  amountInr: number;
  merchantUpiId: string;
}) {
  const [dataUrl, setDataUrl] = useState<string>("");
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    let active = true;
    if (!upiUri) {
      setDataUrl("");
      return;
    }
    QRCode.toDataURL(upiUri, {
      width: 260,
      margin: 2,
      color: {
        dark: "#050505",
        light: "#FFFFFF",
      },
      errorCorrectionLevel: "M",
    })
      .then((url) => {
        if (active) setDataUrl(url);
      })
      .catch(() => {
        if (active) setDataUrl("");
      });
    return () => {
      active = false;
    };
  }, [upiUri]);

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(upiUri);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Ignore clipboard failures on non-HTTPS previews
    }
  }

  return (
    <div
      className="glass-card featured"
      style={{
        display: "grid",
        gap: 12,
        justifyItems: "center",
        textAlign: "center",
        padding: 20,
      }}
    >
      <span className="badge">DYNAMIC UPI ORDER QR • ONE-TIME</span>
      <div
        style={{
          background: "#FFFFFF",
          borderRadius: 16,
          padding: 12,
          border: "2px solid #d4af37",
          display: "inline-flex",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        {dataUrl ? (
          <img
            src={dataUrl}
            alt={`UPI QR code for ${orderRef}`}
            width={220}
            height={220}
            style={{ display: "block", borderRadius: 8 }}
          />
        ) : (
          <div style={{ width: 220, height: 220, color: "#050505", display: "grid", placeItems: "center" }}>
            Generating QR...
          </div>
        )}
      </div>

      <div style={{ fontSize: 26, fontWeight: 700, color: "#f3d579" }}>
        {formatInr(amountInr)}
      </div>
      <div style={{ fontSize: 13, color: "#b8b0a2" }}>
        Merchant VPA: <span className="font-mono" style={{ color: "#f4efe6" }}>{merchantUpiId || "primeclub@okaxis"}</span>
      </div>
      <div className="font-mono" style={{ fontSize: 12, color: "#d4af37" }}>
        Order Ref: {orderRef}
      </div>

      <div style={{ display: "flex", gap: 8, flexWrap: "wrap", justifyContent: "center" }}>
        {upiUri && (
          <a href={upiUri} className="btn-outline" style={{ fontSize: 13, padding: "8px 14px" }}>
            Open UPI App
          </a>
        )}
        <button
          type="button"
          className="btn-outline"
          style={{ fontSize: 13, padding: "8px 14px" }}
          onClick={handleCopy}
        >
          {copied ? "UPI Link Copied" : "Copy UPI Link"}
        </button>
        {dataUrl && (
          <a
            href={dataUrl}
            download={`${orderRef}.png`}
            className="btn-outline"
            style={{ fontSize: 13, padding: "8px 14px" }}
          >
            Download QR
          </a>
        )}
      </div>
    </div>
  );
}
