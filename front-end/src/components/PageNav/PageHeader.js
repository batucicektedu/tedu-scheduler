import React from "react";
import { useLocation } from "react-router-dom";
import { Typography } from "@material-ui/core";
import PageNav, { PAGES } from "./PageNav";

// Renkli sayfa başlığı: simge, sayfanın adı ve gezinme.
const PageHeader = () => {
    const { pathname } = useLocation()
    const page = PAGES.find(p => p.to === pathname) || {}
    const Icon = page.icon
    return (
        <div className="page-header">
            <Typography variant="h4" component="h1">
                {Icon && <Icon className="page-icon" aria-hidden="true"/>}
                {page.label}
            </Typography>
            <PageNav/>
        </div>
    )
}

export default PageHeader
