#include "AudioCore.h"
#include <cstdio>
#include <cstdlib>
#include <new>
#include <thread>
#include <limits>

static std::atomic<bool> tracking{false};
static std::atomic<int> allocations{0};
void* operator new(std::size_t n) {if(tracking.load())allocations.fetch_add(1);if(void* p=std::malloc(n))return p;throw std::bad_alloc();}
void operator delete(void* p) noexcept {std::free(p);}
void operator delete(void* p,std::size_t) noexcept {std::free(p);}
#define CHECK(x) do {if(!(x)){std::fprintf(stderr,"FAIL line %d: %s\n",__LINE__,#x);std::exit(1);}}while(0)
using namespace boom;
int main() {
    {
        Mixer mixer;
        Sample cymbal, other;
        cymbal.id=41; other.id=42;
        cymbal.pcm.assign(2048,.2f); other.pcm.assign(2048,.1f);
        cymbal.strike=Strike::Plate; cymbal.expressive=true;
        for(auto* sample:{&cymbal,&other}) {
            sample->refs=1;
            Command play;play.kind=Kind::Play;play.sample=sample;
            CHECK(mixer.enqueue(play));
        }
        std::array<float,256> out{};
        mixer.render(out.data(),out.size());
        Command close;close.kind=Kind::Damp;close.dampId=41;close.dampFrames=192;
        CHECK(mixer.enqueue(close));
        tracking=true;mixer.render(out.data(),out.size());tracking=false;
        CHECK(cymbal.refs==0 && other.refs==1);
        CHECK(out[0]>out[191] && out[255]>0.f);
        for(int i=0;i<7;i++)mixer.render(out.data(),out.size());
        CHECK(other.refs==0);
    }
    {
        Mixer mixer;
        Sample stereo;
        stereo.pcm={.12f,.20f};
        stereo.right={-.25f,.34f};
        stereo.refs=1;
        Command command;command.kind=Kind::Play;command.sample=&stereo;
        CHECK(mixer.enqueue(command));
        std::array<float,6> output{};
        mixer.render(output.data(),3,2);
        CHECK(std::abs(output[0]-.12f)<1e-6f && std::abs(output[1]+.25f)<1e-6f);
        CHECK(std::abs(output[2]-.20f)<1e-6f && std::abs(output[3]-.34f)<1e-6f);
        CHECK(output[4]==0.f && output[5]==0.f && stereo.refs==0);
    }
    {
        Mixer m;Sample s;s.pcm.assign(1000,.1f);s.refs=1;
        Command c;c.kind=Kind::Play;c.sample=&s;c.frame=73;CHECK(m.enqueue(c));
        std::array<float,300> out{};tracking=true;m.render(out.data(),137);tracking=false;
        for(int i=0;i<73;i++)CHECK(out[i]==0);CHECK(out[73]>.09f);
        m.render(out.data(),163);CHECK(m.clock==300);m.reset();CHECK(s.refs==0);
    }
    {
        Mixer idle, reference;
        Sample hit;
        hit.pcm.assign(96,.98f);
        auto playAt=[&](Mixer& mixer, uint64_t frame) {
            hit.refs.fetch_add(1);
            Command play; play.kind=Kind::Play; play.sample=&hit; play.frame=frame;
            CHECK(mixer.enqueue(play));
        };
        std::array<float,512> fast{}, full{};
        playAt(idle,0);
        playAt(reference,0);
        idle.render(fast.data(),256,2);
        reference.render(full.data(),256,2);
        CHECK(fast==full && hit.refs==0);

        // A distant command keeps the reference on the normal sample loop.
        Command later; later.kind=Kind::MacroFilter; later.frame=100000;
        CHECK(reference.enqueue(later));
        for(int block=0;block<4;block++) {
            fast.fill(1.f);
            tracking=true;
            idle.render(fast.data(),256,2);
            tracking=false;
            reference.render(full.data(),256,2);
            CHECK(fast==full && idle.peak==0.f && idle.clock==reference.clock);
        }
        playAt(idle,idle.clock+13);
        playAt(reference,reference.clock+13);
        idle.render(fast.data(),256,2);
        reference.render(full.data(),256,2);
        CHECK(fast==full && fast[25]==0.f && fast[26]>.7f && hit.refs==0);
        reference.reset();
    }
    {
        Mixer m;Sample bass,hat;bass.pcm.assign(2000,.1f);hat.pcm.assign(2000,0);
        bass.refs=1;Command b;b.kind=Kind::Play;b.sample=&bass;b.group=2;CHECK(m.enqueue(b));
        std::array<float,512> out{};m.render(out.data(),256);
        hat.refs=1;Command h;h.kind=Kind::Play;h.sample=&hat;h.group=1;CHECK(m.enqueue(h));m.render(out.data(),512);
        CHECK(out[511]>.09f);m.reset();CHECK(bass.refs==0 && hat.refs==0);
    }
    {
        Mixer m;Sample s,quiet;s.pcm.assign(2000,.02f);quiet.pcm.assign(2000,0);
        for(int i=0;i<16;i++){s.refs.fetch_add(1);Command c;c.kind=Kind::Play;c.sample=&s;CHECK(m.enqueue(c));}
        std::array<float,512> out{};m.render(out.data(),256);float previous=out[255];
        quiet.refs=1;Command c;c.kind=Kind::Play;c.sample=&quiet;CHECK(m.enqueue(c));
        tracking=true;m.render(out.data(),512);tracking=false;
        CHECK(std::abs(out[0]-previous)<.001f);CHECK(out[300]<previous);m.reset();CHECK(s.refs==0 && quiet.refs==0);
    }
    {
        Mixer mixer;
        Sample hit;
        hit.pcm.assign(800,.01f);
        const auto burst=[&](int count) {
            for(int i=0;i<count;i++) {
                hit.refs.fetch_add(1);
                Command play;play.kind=Kind::Play;play.sample=&hit;CHECK(mixer.enqueue(play));
            }
        };
        std::array<float,512> out{};
        burst(36);
        tracking=true;
        mixer.render(out.data(),96);
        tracking=false;
        CHECK(hit.refs==32 && mixer.overflow==4);
        mixer.render(out.data(),384);
        CHECK(hit.refs==16);
        burst(16);
        tracking=true;
        mixer.render(out.data(),1);
        CHECK(hit.refs==32);
        mixer.render(out.data(),319);
        tracking=false;
        CHECK(hit.refs==16 && mixer.overflow==4);
        mixer.reset();
        CHECK(hit.refs==0);
    }
    {
        SpscQueue<int,256> q;std::atomic<bool> valid{true};
        std::thread producer([&]{for(int i=0;i<100000;i++)while(!q.push(i))std::this_thread::yield();});
        for(int i=0;i<100000;i++){int value;while(!q.pop(value))std::this_thread::yield();if(value!=i)valid=false;}
        producer.join();CHECK(valid);
    }
    {
        Mixer mixer;
        Sample drum;
        drum.expressive=true;
        drum.pcm.assign(512,.21f);
        std::array<float,640> out{};
        float previous=0;
        for(float gain: {.20f,.45f,.68f,1.f}) {
            std::array<float,5> attacks{};
            for(unsigned hit=0;hit<6;++hit) {
                drum.refs=1;
                Command cmd;cmd.kind=Kind::Play;cmd.sample=&drum;cmd.gain=gain;
                CHECK(mixer.enqueue(cmd));
                tracking=true;mixer.render(out.data(),out.size());tracking=false;
                CHECK(drum.refs==0);
                if(hit==5) CHECK(std::abs(out[0]-attacks[0])<1e-6f);
                else {
                    for(unsigned j=0;j<hit;++j) CHECK(std::abs(out[0]-attacks[j])>.0001f);
                    attacks[hit]=out[0];
                }
            }
            CHECK(attacks[0]/gain>previous);
            previous=attacks[0]/gain;
        }
        for(const auto count:drum.rotation) CHECK(count==6);
    }
    {
        Mixer mixer;
        Sample mallet;
        mallet.pcm.assign(4000,.1f);
        mallet.attackFrames=1024;
        mallet.mallet=true;
        for(int layer=1;layer<=Sample::malletAttacks;layer++)mallet.attacks.insert(mallet.attacks.end(),1024,layer*.012f);
        std::array<float,4000> out{};
        const std::array<float,5> gains{15.f/127,29.f/127,71.f/127,1.f,1.f};
        const std::array<float,5> values{.012f*gains[0],.048f*gains[1],.132f*gains[2],.24f,.204f};
        for(size_t i=0;i<gains.size();i++) {
            mallet.refs=1;
            Command hit;hit.kind=Kind::Play;hit.sample=&mallet;hit.gain=gains[i];CHECK(mixer.enqueue(hit));
            tracking=true;mixer.render(out.data(),out.size());tracking=false;
            CHECK(std::abs(out[0]-values[i])<1e-6f);
            CHECK(std::abs(out[1024]-.1f*gains[i])<1e-6f);
            CHECK(std::abs(out[1024]-out[1023])<1e-6f);
            CHECK(mallet.refs==0);
        }
        for(int voice=0;voice<16;voice++) {
            mallet.refs.fetch_add(1);
            Command hit;hit.kind=Kind::Play;hit.sample=&mallet;CHECK(mixer.enqueue(hit));
        }
        tracking=true;mixer.render(out.data(),out.size());tracking=false;
        CHECK(mixer.peak<=.591f && mixer.peak>.46f);
        CHECK(mallet.refs==0);
    }
    {
        Mixer mixer;
        Sample vibe;
        vibe.vibraphone=true;
        vibe.pcm.assign(16000,.2f);
        vibe.refs=1;
        Command hit;hit.kind=Kind::Play;hit.sample=&vibe;CHECK(mixer.enqueue(hit));
        std::array<float,8200> out{};
        mixer.render(out.data(),1000);
        CHECK(out[999]>.19f);
        Command pedal;pedal.kind=Kind::MalletPedal;pedal.held=false;CHECK(mixer.enqueue(pedal));
        tracking=true;mixer.render(out.data(),out.size());tracking=false;
        CHECK(out[0]>.19f && out[1500]<.025f && out.back()==0.f);
        CHECK(vibe.refs==0);

        vibe.refs=1;
        Command reopen;reopen.kind=Kind::Play;reopen.sample=&vibe;CHECK(mixer.enqueue(reopen));
        pedal.held=false;CHECK(mixer.enqueue(pedal));
        tracking=true;mixer.render(out.data(),2000);tracking=false;
        CHECK(out[0]>.19f && out[1500]<.08f);
        pedal.held=true;CHECK(mixer.enqueue(pedal));
        tracking=true;mixer.render(out.data(),1000);tracking=false;
        CHECK(out[0]>0.01f);
        std::vector<float> tail(13000);
        tracking=true;mixer.render(tail.data(),13000);tracking=false;
        CHECK(vibe.refs==0);
    }
    {
        Sample vibe;
        vibe.vibraphone=true;
        vibe.motorHz=4.f; vibe.motorDepth=.7f;
        vibe.tubeFilter.set(480.0,2.4,rate);
        vibe.motorCos=std::cos(2.0*pi*vibe.motorHz/rate);
        vibe.motorSin=std::sin(2.0*pi*vibe.motorHz/rate);
        for(int i=0;i<2000;i++)vibe.pcm.push_back(.2f*std::sin(2.0*pi*i/100.0));
        auto energyAfter=[&](uint64_t start) {
            Mixer mixer;
            vibe.refs=1;
            Command hit;hit.kind=Kind::Play;hit.sample=&vibe;hit.frame=start;CHECK(mixer.enqueue(hit));
            std::vector<float> out(start+2000);
            tracking=true;mixer.render(out.data(),out.size());tracking=false;
            double energy=0;
            for(size_t i=start+500;i<start+1000;i++)energy+=out[i]*out[i];
            CHECK(vibe.refs==0);
            return energy;
        };
        CHECK(energyAfter(0)>energyAfter(6000)*1.6);
    }
    {
        Mixer mixer;
        Sample openHat, pedalHat;
        openHat.fm=true; openHat.hat=1; openHat.pcm.assign(3000,.20f);
        pedalHat.fm=true; pedalHat.hat=3; pedalHat.pcm.assign(3000,0.f);
        Command play;play.kind=Kind::Play;play.group=3;play.sample=&openHat;openHat.refs=1;
        CHECK(mixer.enqueue(play));
        std::array<float,1000> out{};
        mixer.render(out.data(),100);
        CHECK(std::abs(out[99]-.2f)<1e-6f);
        play.sample=&pedalHat;pedalHat.refs=1;CHECK(mixer.enqueue(play));
        tracking=true;mixer.render(out.data(),out.size());tracking=false;
        CHECK(std::abs(out[0]-.2f)<1e-6f && out[300]>.03f && out[384]==0.f);
        mixer.reset();
        CHECK(openHat.refs==0 && pedalHat.refs==0);
    }
    {
        Mixer mixer;
        Sample fm;fm.fm=true;fm.attackFrames=512;fm.pcm.assign(1200,.24f);
        for(int layer=1;layer<=6;layer++)fm.attacks.insert(fm.attacks.end(),512,layer*.04f);
        std::array<float,1200> out{};
        for(int voice=0;voice<16;voice++) {
            fm.refs.fetch_add(1);
            Command hit;hit.kind=Kind::Play;hit.sample=&fm;CHECK(mixer.enqueue(hit));
        }
        tracking=true;mixer.render(out.data(),out.size());tracking=false;
        CHECK(mixer.peak<=.681f && mixer.peak>.60f);
        CHECK(fm.refs==0);
    }
    {
        Mixer mixer;
        Sample openHat, pedalHat;
        openHat.id=77; openHat.hat=1; openHat.pcm.assign(4800,.20f); openHat.refs=1;
        pedalHat.id=78; pedalHat.hat=3; pedalHat.pcm.assign(4800,0.f);
        Command play; play.kind=Kind::Play; play.group=4; play.sample=&openHat;
        CHECK(mixer.enqueue(play));
        std::array<float,1200> out{};
        mixer.render(out.data(),100);
        CHECK(std::abs(out[99]-.20f)<1e-6f);
        Command damp; damp.kind=Kind::Damp; damp.dampId=77; damp.dampFrames=2400;
        CHECK(mixer.enqueue(damp));
        mixer.render(out.data(),1200);
        const float midAmp=out[1199];
        CHECK(midAmp>.09f && midAmp<.11f);
        play.sample=&pedalHat; pedalHat.refs=1;
        CHECK(mixer.enqueue(play));
        std::array<float,500> choked{};
        tracking=true; mixer.render(choked.data(),choked.size()); tracking=false;
        CHECK(std::abs(choked[0]-midAmp)<.002f && choked[0]<.105f);
        CHECK(choked[383]>0.f && choked[383]<.002f && choked[384]==0.f && openHat.refs==0);

        mixer.reset();
        openHat.refs=1;
        play.sample=&openHat;
        CHECK(mixer.enqueue(play));
        mixer.render(out.data(),64);
        damp.dampFrames=128;
        CHECK(mixer.enqueue(damp));
        mixer.render(out.data(),32);
        damp.dampFrames=2000;
        CHECK(mixer.enqueue(damp));
        std::array<float,128> keepShort{};
        tracking=true; mixer.render(keepShort.data(),keepShort.size()); tracking=false;
        CHECK(keepShort[95]>0.f && keepShort[96]==0.f && openHat.refs==0);
        mixer.reset();
        CHECK(openHat.refs==0 && pedalHat.refs==0);
    }
    CHECK(allocations==0);
    std::puts("PASS: frame offsets, arbitrary buffers, choke isolation, steal fades, SPSC concurrency, MLT and FM layers/headroom, vibraphone pedal, FM hat choke, zero callback allocations");
}
