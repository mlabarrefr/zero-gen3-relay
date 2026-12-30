def shut(pg):
    if pg.is_visible("#jrnSheet"):
        pg.click("#bJClose")
        pg.wait_for_timeout(100)


def goto(pg):
    shut(pg)
    pg.click("#tabs button[data-k=home]")
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(700)


def opn(pg, k):
    shut(pg)
    pg.locator(f"#jrnInfo button[data-e={k}]").click()
    pg.wait_for_timeout(200)
    if pg.locator("#jShB button[data-all]").count():
        pg.click("#jShB button[data-all]")
        pg.wait_for_timeout(100)


def ent(pg, k, n):
    opn(pg, k)
    it = pg.locator("#jShB button[data-i]")
    if it.count():
        it.nth(n).click()
        pg.wait_for_timeout(500)
    return pg.inner_text("#jShB")


def tot(pg):
    shut(pg)
    if pg.is_hidden("#jrnTot"):
        pg.click("#bJrnTot")
        pg.wait_for_timeout(100)
    return pg.inner_text("#jrnTot")
