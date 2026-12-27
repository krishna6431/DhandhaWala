import Link from "next/link";
import { ModuleIcon, icons } from "./icons";

const modules: {
  icon: keyof typeof icons;
  title: string;
  text: string;
}[] = [
  {
    icon: "inventory",
    title: "Inventory",
    text: "Track every SKU and stock level, get low-stock alerts before you run out, and reorder in time.",
  },
  {
    icon: "billing",
    title: "Billing and GST invoices",
    text: "Fast POS billing with GST-ready invoices, UPI payments, and udhaar recorded against the customer.",
  },
  {
    icon: "orders",
    title: "Instagram and WhatsApp orders",
    text: "Walk-in, Instagram, and WhatsApp orders land in one inbox - no more screenshots and missed DMs.",
  },
  {
    icon: "udhaar",
    title: "Udhaar and customer dues",
    text: "A digital khata for every customer balance, with clear dues and gentle payment reminders.",
  },
  {
    icon: "storefront",
    title: "Storefront catalog",
    text: "One shareable link for your whole catalog. Customers browse, pick, and order - you just pack.",
  },
  {
    icon: "ai",
    title: "AI product listings",
    text: "Photo in, listing out. AI writes titles and descriptions, reads receipts, and drafts customer replies.",
  },
];

const previewRows: {
  icon: keyof typeof icons;
  title: string;
  text: string;
  tag: string;
}[] = [
  { icon: "billing", title: "POS billing", text: "GST invoice, UPI and udhaar in one bill", tag: "Billing" },
  { icon: "inventory", title: "Stock watch", text: "Low-stock items flagged before they finish", tag: "Inventory" },
  { icon: "orders", title: "Order inbox", text: "Instagram, WhatsApp and walk-in together", tag: "Orders" },
  { icon: "ai", title: "AI assistant", text: "Listings, receipts and replies drafted for you", tag: "AI" },
];

const steps = [
  {
    title: "Set up your shop",
    text: "Name your shop, pick your shop type, add your UPI ID. Two minutes and your storefront link is ready to share.",
  },
  {
    title: "Add products and stock",
    text: "Bring your catalog in, set prices and stock counts, and let low-stock alerts watch the shelves for you.",
  },
  {
    title: "Sell from everywhere",
    text: "Bill at the counter, take Instagram and WhatsApp orders, collect UPI, and track udhaar - all in one dashboard.",
  },
];

export default function Home() {
  return (
    <main>
      <header className="topnav glass">
        <Link className="brand" href="/">
          <span className="brand-mark" aria-hidden="true">
            D
          </span>
          DhandhaWala
        </Link>
        <nav className="topnav-links" aria-label="Main">
          <Link href="#modules">Modules</Link>
          <Link href="#how">How it works</Link>
          <Link href="/dashboard">Dashboard</Link>
          <Link className="topnav-cta" href="/onboarding">
            Set up your shop
          </Link>
        </nav>
      </header>

      <section className="hero">
        <div>
          <p className="eyebrow">For shopkeepers and Instagram sellers</p>
          <h1>
            Run your whole shop from <span className="gradient-text">one place.</span>
          </h1>
          <p className="subtext">
            Inventory, billing, orders, payments, customers, and reports - plus AI
            that does the boring work. Built for small shops that sell at the
            counter and on Instagram and WhatsApp.
          </p>
          <div className="cta-row">
            <Link className="cta-link" href="/onboarding">
              Set up your shop
              <span aria-hidden="true">→</span>
            </Link>
            <Link className="secondary-link" href="/dashboard">
              Open the dashboard
            </Link>
          </div>
          <ul className="hero-chips">
            <li>
              <strong>GST</strong> invoices
            </li>
            <li>
              <strong>UPI</strong> + udhaar khata
            </li>
            <li>
              <strong>Instagram</strong> storefront link
            </li>
            <li>
              <strong>AI</strong> listings and replies
            </li>
          </ul>
        </div>

        <div className="preview glass" aria-label="DhandhaWala dashboard preview">
          <div className="preview-head">
            <span className="preview-dots" aria-hidden="true">
              <span />
              <span />
              <span />
            </span>
            <span className="preview-title">Your shop, today</span>
            <span className="live-pill">Preview</span>
          </div>
          <div className="preview-rows">
            {previewRows.map((row) => (
              <div className="preview-row" key={row.title}>
                <span className="row-icon">
                  <ModuleIcon name={row.icon} />
                </span>
                <span>
                  <strong>{row.title}</strong>
                  <small>{row.text}</small>
                </span>
                <span className="row-tag">{row.tag}</span>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section className="section" id="modules" aria-label="DhandhaWala modules">
        <div className="section-head">
          <p className="eyebrow">Modules</p>
          <h2>Everything your dukaan runs on</h2>
          <p>
            Six modules that talk to each other, so a bill updates stock, an order
            updates dues, and you never type the same thing twice.
          </p>
        </div>
        <div className="grid">
          {modules.map((module) => (
            <article className="card glass" key={module.title}>
              <span className="card-icon">
                <ModuleIcon name={module.icon} />
              </span>
              <h3>{module.title}</h3>
              <p>{module.text}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="section" id="how" aria-label="How DhandhaWala works">
        <div className="section-head">
          <p className="eyebrow">How it works</p>
          <h2>Online in three small steps</h2>
          <p>No training, no setup fees, no new hardware. If you can use WhatsApp, you can use DhandhaWala.</p>
        </div>
        <div className="steps">
          {steps.map((step, index) => (
            <article className="step glass" key={step.title}>
              <span className="step-number">{index + 1}</span>
              <h3>{step.title}</h3>
              <p>{step.text}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="cta-banner glass">
        <h2>
          Your dukaan, <span className="gradient-text">but smarter.</span>
        </h2>
        <p>
          Set up your shop in two minutes and get a storefront link you can share
          on Instagram and WhatsApp today.
        </p>
        <div className="cta-row">
          <Link className="cta-link" href="/onboarding">
            Set up your shop
            <span aria-hidden="true">→</span>
          </Link>
          <Link className="secondary-link" href="/dashboard">
            See the dashboard
          </Link>
        </div>
      </section>

      <footer className="footer">
        <span>DhandhaWala - SaaS for small shopkeepers and Instagram sellers.</span>
        <nav aria-label="Footer">
          <Link href="#modules">Modules</Link>
          <Link href="/onboarding">Set up your shop</Link>
          <Link href="/dashboard">Dashboard</Link>
        </nav>
      </footer>
    </main>
  );
}
