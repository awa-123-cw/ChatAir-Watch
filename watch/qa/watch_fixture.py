"""Local, fixed test data for ChatAir Watch. Run via adb reverse; no paid API required."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import time
import base64
import struct
import zlib

ANSWER = ("**求解完成**\n两边先减去 2，再除以 5。\n"
          "$$x=\\frac{17-2}{5}=3$$\n"
          "代回检查：$5\\times3+2=17$。")
MORE = ("**验算**\n把 $x=3$ 代入原式。\n"
        "$$5\\times3+2=17$$\n等式两边相等。")


class TestServer(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def send_json(self, value):
        data=json.dumps(value).encode()
        self.send_response(200)
        self.send_header('Content-Type','application/json')
        self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == '/v1/models' and self.headers.get('Authorization') == 'Bearer mock-only':
            return self.send_json({'data':[{'id':'watch-local-test'},{'id':'mock-story'},{'id':'deepseek-flash'}]})
        return self.send_error(404)

    def do_POST(self):
        if self.path in ('/v1/tools/asr','/v1/images/generations'):
            if self.headers.get('Authorization') != 'Bearer mock-only':
                return self.send_error(401)
            raw=self.rfile.read(int(self.headers['Content-Length']))
            if self.path.endswith('/asr'):
                start=raw.find(b'RIFF')
                if start<0 or b'name="file"' not in raw or raw[start+8:start+12]!=b'WAVE':
                    return self.send_error(400)
                if struct.unpack_from('<HHI',raw,start+20)!=(1,1,16000) or struct.unpack_from('<H',raw,start+34)[0]!=16:
                    return self.send_error(400)
                print('PASS speech WAV',flush=True)
                return self.send_json({'text':'海上有雾'})
            config=json.loads(raw)
            assert config['quality']=='max' and config['complexity']=='high' and config['n']==1
            assert config['model']=='gpt-image-2.6-sunburst' and config['prompt']
            w,h=map(int,config['size'].split('x'))
            if config['prompt'].startswith('慢显'):
                time.sleep(5)
            if config['prompt']=='测试失败':
                return self.send_error(503)
            assert max(w,h)<=3840
            def chunk(kind,b):
                return struct.pack('>I',len(b))+kind+b+struct.pack('>I',zlib.crc32(kind+b))
            pix=bytearray()
            for y in range(h):
                v=y/h
                rgb=bytes([int(22+v*58),int(50+v*132),int(78+v*124)])
                rim=abs(v-.41)
                m=int((max(0,.0144-rim**2))**.5*w)
                row=rgb*(w//2-m)+bytes([239,254,255])*2*m+rgb*(w//2-m)
                if v>.56:
                    row=bytes([12,48+int((1-v)*135),73+int((1-v)*122)])*w
                    if y%22<3:
                        r=int(w*(v-.53)*.37)
                        row=row[:3*(w//2-r)]+bytes([112,212,228])*2*r+row[3*(w//2+r):]
                pix.extend(b'\0'+row)
            png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(pix))+chunk(b'IEND',b'')
            print('PASS image',config['size'],flush=True)
            return self.send_json({'data':[{'b64_json':base64.b64encode(png).decode()}]})
        if self.path != '/v1/chat/completions':
            return self.send_error(404)
        if self.headers.get('Authorization') != 'Bearer mock-only':
            return self.send_error(401)
        try:
            size = int(self.headers['Content-Length'])
            if not 0 < size < 1024 * 1024:
                return self.send_error(400)
            body = json.loads(self.rfile.read(size))
            turns = body['messages']
            assert body['model'] in ('watch-local-test','deepseek-flash','deepseek-v4.1-flash') and body['stream']
            if body['model'] in ('deepseek-flash','deepseek-v4.1-flash'):
                assert body['thinking']['type']=='enabled' and body['reasoning_effort']=='max'
                assert body['max_tokens']>8192
            assert all('检验依据' not in item['content'] for item in turns)
            assert turns[-1]['role'] == 'user'
            assert 'LaTeX' in turns[0]['content'] or '灯塔' in turns[0]['content']
        except (KeyError, ValueError, AssertionError, TypeError, IndexError):
            return self.send_error(400)
        if turns[-1]['content'] in ('海水为什么是蓝色的？','再说一次 $x=1$'):
            body = ('站在海边看远处，海面是一片蓝。可把海水舀进杯子里，你看到的却几乎是透明的。\n\n'
                    '关键在于光在水里走了多远。阳光里有各种颜色，海水更容易吸收红光。光穿过的水越深，红色就越弱。'
                    '剩下的蓝光中，有一部分被水分子和微小颗粒散射，回到你的眼睛里。\n\n'
                    '同样的道理也能解释潜水时的现象。红色的珊瑚到了深水中会显得暗淡，拿白光手电一照，颜色又回来了。\n\n'
                    '在均匀的水中，直射光强随距离衰减：$$I(d)=I_0 e^{-k d}$$')
            return self.send_json({'choices':[{'message':{'role':'assistant','content':body,
                'reasoning_content':'光的吸收与散射。先比较一杯水和深海，再看不同颜色的光在水里能走多远。'},'finish_reason':'stop'}]})
        text = MORE if len(turns) > 2 else ANSWER
        if '灯塔' in turns[0]['content']:
            text = '我把灯调亮了一格。\n「听，雾里有船钟。」' if len(turns)<=2 else '「顺着光走。」我推开了通往塔顶的木门。'
        if turns[-1]['content'].strip().lower() == 'slow':
            text = '测试停止生成并保留已收到的内容。\n' * 48
        print('Accepted mock request, messages =', len(turns), flush=True)
        self.send_response(200)
        self.send_header('Content-Type', 'text/event-stream; charset=utf-8')
        self.end_headers()
        try:
            if body['model']=='deepseek-flash':
                for snippet in ['检验依据', '是等式的性质。', '为确认解有效，', '可以将结果', '代回原方程，', '检查左右两边', '是否相等。']:
                    frame = json.dumps({'choices': [{'index': 0, 'delta': {'reasoning_content': snippet}}]})
                    self.wfile.write(('data: ' + frame + '\r\n\r\n').encode())
                    self.wfile.flush()
                    time.sleep(.23)
            for char in text:
                frame = json.dumps({'choices': [{'index': 0, 'delta': {'content': char}}]})
                self.wfile.write(('data: ' + frame + '\r\n\r\n').encode())
                self.wfile.flush()
                time.sleep(.028)
            self.wfile.write(b'data: [DONE]\r\n\r\n')
            self.wfile.flush()
            print('Completed', len(text), 'chunks', flush=True)
        except ConnectionError:
            print('Stopped by client', flush=True)


if __name__ == '__main__':
    with ThreadingHTTPServer(('127.0.0.1', 18871), TestServer) as server:
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
