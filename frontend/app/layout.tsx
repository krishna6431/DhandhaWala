import type { Metadata, Viewport } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: {
    default: "DhandhaWala - Run your whole shop from one place",
    template: "%s | DhandhaWala",
  },
  description:
    "SaaS for small shopkeepers and Instagram sellers: inventory, GST billing, UPI and udhaar, Instagram and WhatsApp orders, storefront catalog, and AI product listings.",
};

export const viewport: Viewport = {
  themeColor: "#0b1020",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
