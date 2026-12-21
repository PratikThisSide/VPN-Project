const controls = document.querySelector(".controls");
const flow = document.querySelector(".flow");
const note = document.querySelector(".flow-note");
const buttons = [...controls.querySelectorAll("button")];

const paths = {
  management: {
    nodes: [
      ["Client or operator", "Account and device requests"],
      ["Spring Boot API", "Authentication and node state"],
      ["PostgreSQL + Redis", "Persistence and rate limiting"],
    ],
    description: "HTTPS requests go to the control plane. PostgreSQL stores state and Redis tracks rate limits.",
  },
  tunnel: {
    nodes: [
      ["WireGuard client", "Configured peer"],
      ["Encrypted UDP tunnel", "Direct connection"],
      ["WireGuard server", "Processes tunnel traffic"],
    ],
    description: "WireGuard sends packets directly between peers. Use the server setup guide to verify a live tunnel.",
  },
  metrics: {
    nodes: [
      ["Spring Boot Actuator", "Exposes metrics"],
      ["Prometheus", "Scrapes and stores samples"],
      ["Grafana", "Queries the data source"],
    ],
    description: "The Compose stack provisions Prometheus and Grafana for local observability.",
  },
};

for (const button of buttons) {
  button.addEventListener("click", () => {
    const path = paths[button.dataset.path];
    const items = path.nodes.map(([name, description]) => {
      const item = document.createElement("li");
      const label = document.createElement("strong");
      const detail = document.createElement("span");
      label.textContent = name;
      detail.textContent = description;
      item.append(label, detail);
      return item;
    });

    for (const option of buttons) {
      option.setAttribute("aria-pressed", String(option === button));
    }

    flow.replaceChildren(...items);
    note.textContent = path.description;
  });
}

controls.hidden = false;
