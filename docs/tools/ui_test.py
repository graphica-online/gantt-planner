# Проверка интерфейса (пока он считает всё сам, в браузере). После связки с Java часть проверок надо переписать.
# Запуск из корня репозитория: pip install playwright; playwright install chromium; python docs/tools/ui_test.py
from pathlib import Path
from playwright.sync_api import sync_playwright
PAGE=Path('src/main/resources/static/index.html').resolve().as_uri()
with sync_playwright() as p:
    b=p.chromium.launch(); pg=b.new_page(viewport={'width':1440,'height':860}); errs=[]
    pg.on('pageerror',lambda e:errs.append(str(e))); pg.on('console',lambda m:m.type=='error' and errs.append(m.text))
    pg.goto(PAGE); ev=pg.evaluate
    def ok(n,c): print(('PASS ' if c else 'FAIL ')+n)
    state=lambda:ev('snap()')
    U='.bar-tools [data-hist="undo"]'; R='.bar-tools [data-hist="redo"]'
    ok('disabled at start',pg.locator(U).is_disabled() and pg.locator(R).is_disabled())
    a=state()
    pg.click('[data-task="6"]'); pg.click('[data-mode="with"]'); pg.select_option('#withdep','2'); ok('made parallel',ev('task(6).mode')=='with')
    pg.click('.panel [data-hist="undo"]'); pg.click('.panel [data-hist="undo"]'); ok('undo parallel',state()==a and ev('task(6).mode')=='after')
    pg.click('.panel [data-hist="redo"]'); pg.click('.panel [data-hist="redo"]'); ok('redo parallel',ev('task(6).mode')=='with')
    pg.click('[data-act="close"]'); pg.keyboard.press('Control+z'); pg.keyboard.press('Control+z'); ok('ctrl+z',state()==a)
    pg.keyboard.press('Control+Shift+Z'); ok('ctrl+shift+z',state()!=a); pg.keyboard.press('Control+z')
    # drag = one step
    ev("document.querySelector('.chart').scrollLeft=0")
    bx=pg.locator('[data-bar="2"] u').bounding_box(); pg.mouse.move(bx['x']+4,bx['y']+10); pg.mouse.down(); pg.mouse.move(bx['x']+125,bx['y']+10,steps=12); pg.mouse.up()
    ok('resized',ev('task(2).dur')>4); pg.click(U); ok('drag undone in one step',state()==a)
    # typing = one step
    pg.click('#hdesc'); pg.keyboard.press('End'); pg.keyboard.type(' Новый текст'); pg.click(U); ok('typing undone in one step',state()==a)
    pg.click('#htitle'); pg.keyboard.type('X'); pg.click(U); ok('title undo',state()==a)
    # create, delete project
    pg.click('.bar-tools [data-act="newt"]'); pg.click('[data-act="create"]'); pg.click(U); ok('undo create',state()==a); pg.click(R); ok('redo create',ev('proj().tasks.length')==9); pg.click(U)
    pg.click('.titleline [data-menu]'); pg.click('[data-pact="del"]'); pg.click('#toast [data-act="undo"]'); ok('undo delete project',state()==a and ev('view')==1)
    pg.click('.row [data-check="2"]'); ok('redo cleared by new action',pg.locator(R).is_disabled()); pg.click(U)
    pg.click('[data-toggle="3"]'); ok('collapse not in history',state()==a); pg.click('[data-toggle="3"]')
    # colors
    pg.click('[data-task="2"]'); ok('20 colors',pg.locator('.panel .colors button').count()==20)
    pg.click('.panel [data-color="#E50000"]'); ok('solid bar',ev("getComputedStyle(document.querySelector('[data-bar=\"2\"]')).backgroundColor")=='rgb(229, 0, 0)')
    ev("(()=>{const i=document.querySelector('.panel [data-custom]');i.value='#12ab34';i.dispatchEvent(new Event('input',{bubbles:true}));i.dispatchEvent(new Event('change',{bubbles:true}))})()")
    ok('custom color',ev('task(2).color')=='#12ab34'); pg.wait_for_timeout(300); pg.screenshot(path='a5.png'); pg.click('[data-act="close"]')
    pg.click('.titleline [data-menu]'); pg.click('[data-pact="edit"]'); pg.fill('#pdesc','Описание из настроек'); pg.wait_for_timeout(200); pg.screenshot(path='b5.png'); pg.click('[data-act="done"]')
    ok('desc shown',pg.input_value('#hdesc')=='Описание из настроек'); pg.click('aside [data-go="0"]'); ok('desc on card',pg.locator('.carddesc').count()==1); pg.screenshot(path='c5.png')
    pg.reload(); ok('persist',ev('task(2).color')=='#12ab34')
    print(errs); b.close()
