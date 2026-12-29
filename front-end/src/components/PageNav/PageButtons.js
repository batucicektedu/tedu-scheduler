import React from "react";
import { Link as RouterLink, useLocation } from "react-router-dom";
import { Button } from "@material-ui/core";
import { PAGES } from "./PageNav";
import "./PageNav.scss";
import "./PageColors.scss";

// Ana ekranın altındaki gezinme butonları; bulunulan sayfa dışındakileri gösterir.
const PageButtons = () => {
    const { pathname } = useLocation()
    return (
        <nav aria-label="Sayfalar" className="page-buttons">
            {PAGES.filter(p => p.to !== pathname).map(p => {
                const Icon = p.icon
                return (
                    <Button key={p.to} component={RouterLink} to={p.to} variant="outlined"
                            className={`page-button ${p.hue}`} onClick={() => window.scrollTo(0, 0)}
                            startIcon={Icon && <Icon/>}>
                        {p.label}
                    </Button>
                )
            })}
        </nav>
    )
}

export default PageButtons
