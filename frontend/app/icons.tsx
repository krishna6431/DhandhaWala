type IconProps = {
  path: string;
};

function Icon({ path }: IconProps) {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d={path} />
    </svg>
  );
}

export const icons = {
  inventory: "M21 8l-9-5-9 5v8l9 5 9-5V8z M3 8l9 5 9-5 M12 13v8",
  billing: "M6 2h12v20l-3-2-3 2-3-2-3 2V2z M9 7h6 M9 11h6 M9 15h4",
  orders: "M6 7h15l-1.5 9h-12z M6 7L5 3H2 M9 20a1 1 0 100-2 1 1 0 000 2z M18 20a1 1 0 100-2 1 1 0 000 2z",
  udhaar: "M17 21v-2a4 4 0 00-4-4H5a4 4 0 00-4 4v2 M9 11a4 4 0 100-8 4 4 0 000 8z M23 21v-2a4 4 0 00-3-3.87 M16 3.13a4 4 0 010 7.75",
  storefront: "M3 9l1.5-5h15L21 9 M3 9v11a1 1 0 001 1h16a1 1 0 001-1V9 M3 9a3 3 0 006 0 3 3 0 006 0 3 3 0 006 0 M9 21v-6h6v6",
  ai: "M12 2l1.8 5.2L19 9l-5.2 1.8L12 16l-1.8-5.2L5 9l5.2-1.8L12 2z M19 15l.9 2.6L22.5 18.5l-2.6.9L19 22l-.9-2.6-2.6-.9 2.6-.9L19 15z",
  overview: "M3 12l9-9 9 9 M5 10v10h5v-6h4v6h5V10",
  sales: "M3 3v18h18 M7 15l4-5 3 3 5-7",
  alert: "M12 9v4 M12 17h.01 M10.3 3.9L1.8 18a2 2 0 001.7 3h17a2 2 0 001.7-3L13.7 3.9a2 2 0 00-3.4 0z",
  arrow: "M5 12h14 M13 6l6 6-6 6",
};

export function ModuleIcon({ name }: { name: keyof typeof icons }) {
  return <Icon path={icons[name]} />;
}
