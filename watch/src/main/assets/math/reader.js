'use strict';
(function () {
    const host = document.getElementById('math');
    function append(tag, text, className) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        node.textContent = text;
        host.appendChild(node);
        return node;
    }

    function text(source) {
        const markdown = /(^|\n)(?:#{1,6} +([^\n]+)|[-*] +)|\*\*([^*\n]+)\*\*/g;
        const literal = s => host.appendChild(document.createTextNode(s.replace(/\\\$/g, '$')));
        let found, last = 0;
        while ((found = markdown.exec(source)) !== null) {
            literal(source.slice(last, found.index));
            if (found[3]) append('strong', found[3]);
            else {
                if (found[1]) literal(found[1]);
                if (found[2]) append('span', found[2], 'heading');
                else literal('• ');
            }
            last = markdown.lastIndex;
        }
        literal(source.slice(last));
    }

    function measure() {
        // The host's intrinsic height is independent of the native viewport height.
        const height = Math.ceil(host.getBoundingClientRect().height);
        if (height > 0) document.title = 'math:' + height;
    }

    window.typeset = function (items, size) {
        if (!window.katex) return;
        host.textContent = '';
        host.style.fontSize = size + 'px';
        for (let i = 0; i < items.length; i++) {
            const kind = items[i][0], source = items[i][1];
            if (kind === 'block' || kind === 'inline') {
                const block = kind === 'block';
                const node = append('span', '', block ? 'math block' : 'math');
                try {
                    katex.render(source, node, {displayMode: block, trust: false, strict: 'ignore',
                        errorColor: '#cce8ec', throwOnError: false, maxSize: 8, maxExpand: 400,
                        output: 'html'});
                } catch (invalid) {
                    node.textContent = source;
                }
            } else if (kind === 'user' || kind === 'assistant') {
                append('div', source, kind);
            } else if (kind === 'pre' || kind === 'code') {
                append(kind, source);
            } else {
                let prose = source;
                // An inline formula is an atomic line box. Keep closing punctuation in that box.
                if (i > 0 && items[i - 1][0] === 'inline') {
                    const punctuation = /^[，。、；：！？）》」』】]+/.exec(prose);
                    if (punctuation) {
                        host.lastChild.appendChild(document.createTextNode(punctuation[0]));
                        prose = prose.slice(punctuation[0].length);
                    }
                }
                if (i > 0 && items[i - 1][0] === 'block') prose = prose.replace(/^\r?\n/, '');
                if (i + 1 < items.length && items[i + 1][0] === 'block') prose = prose.replace(/\r?\n$/, '');
                text(prose);
            }
        }
        requestAnimationFrame(measure);
        if (document.fonts) document.fonts.ready.then(measure);
        window.addEventListener('resize', measure);
    };
}());
