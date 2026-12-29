import React from "react";
import { Link as RouterLink, useLocation } from "react-router-dom";
import { Link } from "@material-ui/core";
import { Event, MenuBook, People, ViewWeek } from "@material-ui/icons";
import "./PageNav.scss";

export const PAGES = [
    { to: "/", label: "Haftalık Program", icon: Event, hue: "hue-brown" },
    { to: "/students", label: "Öğrenci Yönetimi", icon: People, hue: "hue-violet" },
    { to: "/curricula", label: "Müfredatlar", icon: MenuBook, hue: "hue-teal" },
    { to: "/packages", label: "Ders Paketleri", icon: ViewWeek, hue: "hue-blue" },
]

// Sayfalar arası küçük gezinme satırı; bulunulan sayfa kalın ve aria-current="page".
const PageNav = () => {
    const { pathname } = useLocation()
    return (
        <nav aria-label="Sayfalar" className="page-nav">
            {PAGES.map(p => {
                const current = pathname === p.to
                return (
                    <Link key={p.to} component={RouterLink} to={p.to}
                          className={current ? "page-nav-link current" : "page-nav-link"}
                          aria-current={current ? "page" : undefined}>
                        {p.label}
                    </Link>
                )
            })}
        </nav>
    )
}

export default PageNav
