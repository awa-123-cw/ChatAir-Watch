"""Run with Python 3.10+, websockets 15+, and adb reverse on an isolated emulator or QA watch package."""
import asyncio
import json
import math
import struct
from http import HTTPStatus
from websockets.asyncio.server import serve
from websockets.exceptions import ConnectionClosed


def voices(connection, request):
    if request.path.startswith('/empty/v1/audio/voices?'):
        return connection.respond(HTTPStatus.OK, '{"object":"list","data":[],"has_more":false}')
    if request.path.startswith('/partial/v1/audio/voices?'):
        if 'after=' in request.path:
            return connection.respond(HTTPStatus.SERVICE_UNAVAILABLE, 'temporary')
        return connection.respond(HTTPStatus.OK, json.dumps({
            'data': [{'id':'manual-0','name':'第一页'}], 'has_more':True, 'next_cursor':'cursor'
        }))
    if request.path.startswith('/v1/audio/voices?'):
        if request.headers.get('Authorization') != 'Bearer mock-only':
            return connection.respond(HTTPStatus.UNAUTHORIZED, 'unauthorized')
        if 'after=next' in request.path:
            return connection.respond(HTTPStatus.OK, json.dumps({
                'data': [{'id':'distant-2','name':'远海'}], 'has_more':False
            }))
        payload = {'data': [
            {'id': 'mock-harbor', 'name': '海港', 'object': 'audio.voice'},
            {'id': '40367e53-0491-4127-b2e2-4ec84fbbe247', 'name': '爱弥斯', 'object': 'audio.voice'},
            {'id': 'mock-rejected', 'name': '不可用样本', 'object': 'audio.voice'},
        ] + [{'id':f'mock-{n}', 'name':f'样本 {n}'} for n in range(12)],
            'has_more': True, 'next_cursor':'next'}
        return connection.respond(HTTPStatus.OK, json.dumps(payload))


async def call(ws):
    assert ws.request.path == '/v1/realtime?model=moss-live-1.1'
    assert ws.request.headers.get('Authorization') == 'Bearer mock-only'
    print('PASS websocket connected', flush=True)

    async def notify(action, **fields):
        await ws.send(json.dumps(dict(action=action, data=fields)))

    async def expect(action):
        frame = json.loads(await ws.recv())
        assert frame['action'] == action
        return frame

    await expect('attach_session')
    await notify('session_attached', session_id='local')
    voice = ''
    update = json.loads(await ws.recv())
    if update['action'] == 'change_voice':
        voice = update['voice_name']
        await notify('voice_changed', name=voice)
        print('PASS opening voice',voice,flush=True)
        update = await expect('session.update')
    assert update['action'] == 'session.update' and update['session']['reply_language']=='zh'
    await notify('session.updated', error='')
    config = await expect('media.configure')
    assert config['output_audio'] == dict(format='pcm16', sample_rate=16000)
    assert config['playback'] == 'client'
    await notify('media.configured', error='', output_audio=dict(format='pcm16', sample_rate=16000, channels=1))
    print('PASS media configured', flush=True)
    ids = dict(run_id='r1', turn_id='t1')
    blocks = 0
    acks = 0
    try:
        async for event in ws:
            if isinstance(event, bytes):
                assert len(event) == 640
                blocks += 1
                if blocks in (1, 30, 78, 114):
                    print('mic blocks', blocks, flush=True)
                if voice == 'mock-level':
                    if blocks == 15:
                        await notify('response.audio.started', **ids)
                        tone = b''.join(struct.pack('<h', int(500*math.sin(i*math.pi/16))) for i in range(1600))
                        for n in range(140):
                            await notify('response.audio.context', chunk_id=str(n), **ids)
                            await ws.send(tone)
                        await notify('response.audio.done', **ids)
                    continue
                if voice == 'mock-barge' and blocks > 114:
                    if blocks == 135:
                        await notify('input.speech.started')
                    if blocks == 151:
                        await notify('input.speech.stopped')
                    if blocks == 155:
                        await notify('response.audio.stop', **ids)
                    if blocks == 201:
                        new = dict(run_id='r2', turn_id='t2')
                        await notify('response.audio.started', **new)
                        await notify('output.transcript.updated', text='接着说。', **new)
                        await notify('response.audio.context', chunk_id='0', **new)
                        await ws.send(bytes(25600))
                        await notify('response.audio.done', **new)
                    if blocks == 212:
                        await notify('response.audio.stop', **ids)
                        await notify('output.transcript.updated', text='迟到的旧字幕', **ids)
                    continue
                if blocks == 30:
                    await notify('input.speech.started')
                if blocks == 78:
                    await notify('input.speech.stopped')
                    await notify('input.transcript.done', turn=1, text='今天海边有雾吗？从这里能看到远处的灯塔吗？')
                if blocks == 114:
                    await notify('response.audio.started', **ids)
                    await notify('input.transcript.revised', turn=1, text='今天海边有雾吗？从这里能看到远处的灯塔和渔船吗？')
                    await notify('output.transcript.updated', text='雾正在散，能看见灯塔了。', **ids)
                    for n in range(32):
                        await notify('response.audio.context', chunk_id=str(n), **ids)
                        await ws.send(b''.join(struct.pack('<h', int(8600 * math.sin(i*math.pi*.0275) *
                            math.sin(i*math.pi/1600) * (.67+.32*math.cos(n*.47)))) for i in range(1600)))
                    await notify('response.audio.done', **ids)
            else:
                frame = json.loads(event)
                action = frame['action']
                if voice == 'mock-barge' and frame.get('run_id') == 'r2':
                    if action == 'playback.chunk.completed':
                        assert frame['chunk_id'] == '0'
                        print('PASS second chunk', flush=True)
                    elif action == 'playback.completed':
                        print('PASS second playback', flush=True)
                        await notify('response.ended', status='completed', run_id='r2', turn_id='t2')
                    else:
                        raise AssertionError(action)
                    continue
                if action == 'change_voice':
                    name=frame['voice_name']
                    if name == 'mock-rejected':
                        await notify('error', message='voice unavailable')
                        # An ordered marker lets the device check the preference after the error.
                        await notify('output.transcript.done', run_id='reject', turn_id='test', text='已拒绝换声')
                        print('PASS rejected voice', name, flush=True)
                        continue
                    await notify('voice_changed',name=name)
                    print('PASS changed voice',name,flush=True)
                if action == 'mic_state':
                    print('mic', frame['enabled'], flush=True)
                if action == 'playback.chunk.completed':
                    assert int(frame['chunk_id']) == acks
                    acks += 1
                    answer='雾正在散，能看见灯塔了。你看，最远处那道白光每隔十秒亮一次。再往左，礁石旁边停着两艘蓝色的小渔船。'
                    if acks in (6,12,18,24):
                        await notify('output.transcript.updated', text=answer[:13+acks*2], **ids)
                    if acks==30:
                        await notify('output.transcript.done', text=answer, **ids)
                if action == 'playback.completed':
                    assert acks == (140 if voice == "mock-level" else 32)
                    print('PASS playback', acks, 'mic blocks', blocks, flush=True)
                    await notify('response.ended', status='completed', **ids)
                if action == 'response.cancel':
                    await notify('response.audio.stop', **ids)
                if action == 'playback.stopped':
                    assert 'played_audio_ms' in frame
                    print('PASS interruption', flush=True)
                    await notify('response.interrupted', **ids)
                if action == 'session.close':
                    print('PASS close, mic blocks', blocks, flush=True)
                    await notify('session.closed')
                    return
    except ConnectionClosed:
        pass


async def main():
    async with serve(call, '127.0.0.1', 18872, process_request=voices):
        await asyncio.Future()


if __name__ == '__main__':
    asyncio.run(main())
